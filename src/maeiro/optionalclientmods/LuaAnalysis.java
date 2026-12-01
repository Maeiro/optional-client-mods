package maeiro.optionalclientmods;

import org.luaj.vm2.ast.*;
import org.luaj.vm2.parser.LuaParser;
import java.io.StringReader;
import java.util.*;

public final class LuaAnalysis extends Visitor {
    public enum Effect { MENU, SERVER, DYNAMIC, UNKNOWN, PRESENTATION }
    public record Finding(Effect effect, int line, String reason) {}
    public record Result(List<Finding> findings, Set<String> requires) {
        public boolean has(Effect effect) { return findings.stream().anyMatch(f -> f.effect() == effect); }
        public boolean sharedCandidate() {
            return !has(Effect.MENU) && !has(Effect.SERVER) && !has(Effect.DYNAMIC) && !has(Effect.UNKNOWN);
        }
    }

    private static final Set<String> PURE = Set.of("assert", "error", "ipairs", "pairs", "next", "tonumber", "tostring", "type", "select", "unpack", "print", "getText", "getTextOrNull", "isClient", "isServer");
    private static final Set<String> DYNAMIC = Set.of("load", "loadstring", "dofile", "setfenv", "getfenv", "debug.getregistry");
    private static final Set<String> WORLD = Set.of("AddItem", "addItem", "setHealth", "setInfected", "createItem", "AddWorldInventoryItem");
    private static final Set<String> UI_TYPES = Set.of("ISLabel", "ISButton", "ISPanel", "ISPanelJoypad", "ISUIElement", "ISTextEntryBox", "ISImage", "ISScrollingListBox");
    private final List<Finding> findings = new ArrayList<>();
    private final Set<String> requires = new LinkedHashSet<>();
    private final Map<Variable, Exp> aliases = new IdentityHashMap<>();
    private final Set<Variable> rebound = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Variable, String> locals = new IdentityHashMap<>();
    private final Set<String> functions = new HashSet<>();
    private final Set<String> tables = new HashSet<>();
    private final Map<Exp, String> derivedTypes = new IdentityHashMap<>();
    private static final Properties VANILLA_COMMANDS = vanillaCommands();

    private LuaAnalysis() {}

    public static Result inspect(String source) {
        try {
            if (source.length() > 2_000_000) throw new IllegalArgumentException("source exceeds analysis limit");
            Chunk chunk = new LuaParser(new StringReader(source)).Chunk();
            chunk.accept(new NameResolver());
            LuaAnalysis analysis = new LuaAnalysis();
            chunk.accept(analysis.new Definitions());
            for (Variable variable : analysis.rebound) {
                analysis.aliases.remove(variable);
                analysis.functions.remove(analysis.locals.get(variable));
                analysis.tables.remove(analysis.locals.get(variable));
            }
            chunk.accept(analysis);
            return new Result(List.copyOf(analysis.findings), Collections.unmodifiableSet(new LinkedHashSet<>(analysis.requires)));
        } catch (Exception | org.luaj.vm2.parser.TokenMgrError | StackOverflowError error) {
            String message = String.valueOf(error.getMessage()).replace('\n', ' ').replace('\r', ' ');
            if (message.length() > 180) message = message.substring(0, 180);
            return new Result(List.of(new Finding(Effect.DYNAMIC, 0, "Lua parse inconclusive: " + message)), Set.of());
        }
    }

    private final class Definitions extends Visitor {
        @Override public void visit(Stat.LocalAssign stat) {
            for (int i = 0; i < stat.names.size(); i++) {
                Name name = (Name) stat.names.get(i);
                Exp value = stat.values != null && i < stat.values.size() ? (Exp) stat.values.get(i) : null;
                if (value != null) aliases.put(name.variable, value);
                String key = symbol(name);
                if (value instanceof TableConstructor) tables.add(key);
                if (value instanceof Exp.AnonFuncDef) functions.add(key);
                if (derived(value)) derivedTypes.put(value, key);
            }
            super.visit(stat);
        }
        @Override public void visit(Stat.LocalFuncDef stat) {
            functions.add(symbol(stat.name));
            super.visit(stat);
        }
        @Override public void visit(Stat.FuncDef stat) {
            if ((stat.name.dots == null || stat.name.dots.isEmpty()) && stat.name.method == null
                    && stat.name.name.variable != null && stat.name.name.variable.isLocal()) rebound.add(stat.name.name.variable);
            functions.add(functionName(stat.name));
            super.visit(stat);
        }
        @Override public void visit(Stat.Assign stat) {
            for (int i = 0; i < stat.vars.size(); i++) {
                Exp target = (Exp) stat.vars.get(i);
                if (target instanceof Exp.NameExp name && name.name.variable != null && name.name.variable.isLocal()) rebound.add(name.name.variable);
                Exp value = i < stat.exps.size() ? (Exp) stat.exps.get(i) : null;
                if (target instanceof Exp.NameExp name && value instanceof TableConstructor) tables.add(symbol(name.name));
                if (value instanceof Exp.AnonFuncDef) functions.add(path(target));
                if (derived(value)) derivedTypes.put(value, path(target));
            }
            super.visit(stat);
        }
    }

    private String symbol(Name name) {
        if (name.variable == null || !name.variable.isLocal()) return name.name;
        return locals.computeIfAbsent(name.variable, key -> "$" + name.name + "#" + locals.size());
    }

    private String path(Exp expression) { return path(expression, new HashSet<>()); }
    private String path(Exp expression, Set<Variable> resolving) {
        if (expression instanceof Exp.NameExp name) {
            Exp alias = aliases.get(name.name.variable);
            if (alias != null && !(alias instanceof TableConstructor) && !(alias instanceof Exp.AnonFuncDef) && !derived(alias)
                    && resolving.add(name.name.variable)) return path(alias, resolving);
            return symbol(name.name);
        }
        if (expression instanceof Exp.ParensExp parens) return path(parens.exp, resolving);
        if (expression instanceof Exp.FieldExp field) return trimGlobal(path(field.lhs, resolving) + "." + field.name.name);
        if (expression instanceof Exp.IndexExp index) {
            String key = literal(index.exp);
            return key == null ? "?" : trimGlobal(path(index.lhs, resolving) + "." + key);
        }
        if (expression instanceof Exp.MethodCall call) return path(call.lhs, resolving) + "." + call.name + "()";
        if (expression instanceof Exp.FuncCall call) return path(call.lhs, resolving) + "()";
        return "?";
    }

    private String trimGlobal(String value) { return value.startsWith("_G.") ? value.substring(3) : value; }
    private String functionName(FuncName name) {
        Exp alias = aliases.get(name.name.variable);
        String result = alias != null && !derived(alias) && !(alias instanceof TableConstructor) && !(alias instanceof Exp.AnonFuncDef)
                ? path(alias) : symbol(name.name);
        if (name.dots != null) for (Object dot : name.dots) result += "." + dot;
        if (name.method != null) result += "." + name.method;
        return trimGlobal(result);
    }
    private static String literal(Exp expression) {
        if (expression instanceof Exp.Constant constant && constant.value.type() == org.luaj.vm2.LuaValue.TSTRING) return constant.value.tojstring();
        return null;
    }
    private Exp argument(Exp.FuncCall call, int index) {
        return call.args.exps != null && index < call.args.exps.size() ? (Exp) call.args.exps.get(index) : null;
    }
    private String constantString(Exp value) {
        if (value instanceof Exp.NameExp name && aliases.containsKey(name.name.variable)) {
            Exp alias = aliases.get(name.name.variable);
            return literal(alias);
        }
        return literal(value);
    }
    private void add(Effect effect, SyntaxElement element, String reason) {
        Finding finding = new Finding(effect, element.beginLine, reason);
        if (!findings.contains(finding)) findings.add(finding);
    }
    private boolean menu(String target) {
        return target.matches("^(MainScreen|ConnectToServer|ServerSettingsScreen)(\\..*)?$");
    }

    @Override public void visit(Stat.FuncDef stat) {
        String name = functionName(stat.name);
        if (menu(name)) add(Effect.MENU, stat, "replaces menu/connection function " + name);
        else if (name.contains("Action.")) add(Effect.UNKNOWN, stat, "changes timed-action function " + name);
        super.visit(stat);
    }
    @Override public void visit(Stat.Assign stat) {
        for (Object value : stat.vars) {
            Exp target = (Exp) value;
            String name = path(target);
            if (menu(name)) add(Effect.MENU, stat, "writes menu/connection state " + name);
            else if (!(target instanceof Exp.NameExp) && tables.stream().noneMatch(table -> name.startsWith(table + "."))) {
                add(Effect.UNKNOWN, stat, "writes state with unresolved owner " + name);
            }
        }
        super.visit(stat);
    }
    @Override public void visit(Exp.FuncCall call) { inspectCall(call, false); super.visit(call); }
    @Override public void visit(Exp.MethodCall call) { inspectCall(call, true); super.visit(call); }

    private void inspectCall(Exp.FuncCall call, boolean method) {
        String receiver = path(call.lhs);
        String name = method ? receiver + "." + ((Exp.MethodCall) call).name : receiver;
        String leaf = method ? ((Exp.MethodCall) call).name : name.substring(name.lastIndexOf('.') + 1);
        if (name.equals("require")) {
            String module = constantString(argument(call, 0));
            if (module == null) add(Effect.DYNAMIC, call, "dynamic require cannot be resolved");
            else {
                requires.add(module);
                if (module.startsWith("OptionScreens/")) add(Effect.MENU, call, "imports menu module " + module);
            }
        } else if (DYNAMIC.contains(name) || name.startsWith("luajava.") || name.startsWith("debug.")) {
            add(Effect.DYNAMIC, call, "dynamic code/reflection " + name);
        } else if (name.equals("sendClientCommand")) {
            String module = constantString(argument(call, 0));
            int commandIndex = 1;
            if (module == null) { module = constantString(argument(call, 1)); commandIndex = 2; }
            String command = constantString(argument(call, commandIndex));
            if (VANILLA_COMMANDS.containsKey(module + "." + command)) add(Effect.UNKNOWN, call, "vanilla server handler exists: " + module + "." + command);
            else add(Effect.SERVER, call, "custom/unknown client command requires server handler: " + module);
        } else if (name.equals("sendServerCommand") || name.equals("addZombiesInOutfit")) {
            add(Effect.SERVER, call, "world/network mutation " + name);
        } else if (WORLD.contains(leaf)) {
            boolean knownWorldOwner = receiver.matches("^(getPlayer|getSpecificPlayer|getCell|getSquare)\\(\\).*" );
            add(knownWorldOwner ? Effect.SERVER : Effect.UNKNOWN, call, "mutation owner " + (knownWorldOwner ? "world: " : "not proven: ") + name);
        } else if (method && Set.of("transmitModData", "transmitUpdatedSpriteToClients", "syncIsoObject").contains(leaf)) {
            add(Effect.UNKNOWN, call, "vanilla synchronization; payload not proven: " + name);
        } else if (method && leaf.equals("derive") && receiver.matches(".*Action$")) {
            String type = derivedTypes.get(call);
            boolean serverCompletion = type != null && functions.contains(type + ".complete");
            add(serverCompletion ? Effect.SERVER : Effect.UNKNOWN, call,
                    serverCompletion ? "custom timed-action type defines server complete(): " + type
                            : "custom timed-action execution context unresolved: " + receiver);
        } else if (menu(receiver) && !leaf.matches("^(get|is|has).*")) {
            add(Effect.MENU, call, "changes menu through " + name);
        } else if (Set.of("rawset", "setmetatable", "table.insert", "table.remove", "table.sort").contains(name)
                && menu(path(argument(call, 0)))) {
            add(Effect.MENU, call, "indirect menu mutation through " + name);
        } else if (name.startsWith("Events.OnClientCommand.") || name.startsWith("Events.OnServerCommand.")) {
            add(Effect.SERVER, call, "registers custom network event " + name);
        } else if (name.startsWith("Events.OnConnected.") || name.startsWith("Events.OnConnectFailed.") || name.startsWith("Events.OnResetLua.")) {
            add(Effect.MENU, call, "registers connection lifecycle callback " + name);
        } else if (name.equals("pcall") || name.equals("xpcall")) {
            String target = path(argument(call, 0));
            if ((target.equals("require") || target.equals("sendClientCommand") || target.equals("sendServerCommand") || DYNAMIC.contains(target))
                    && argument(call, 0) instanceof Exp.PrimaryExp function) {
                int start = name.equals("xpcall") ? 2 : 1;
                List<?> arguments = call.args.exps == null ? List.of() : call.args.exps;
                Exp.FuncCall forwarded = new Exp.FuncCall(function, new FuncArgs(new ArrayList<>(arguments.subList(Math.min(start, arguments.size()), arguments.size()))));
                forwarded.beginLine = call.beginLine;
                inspectCall(forwarded, false);
            }
            if (!functions.contains(target) && !PURE.contains(target) && !(argument(call, 0) instanceof Exp.AnonFuncDef)) {
                add(Effect.UNKNOWN, call, "protected call has unresolved effect: " + target);
            }
        } else if (PURE.contains(name) || functions.contains(name) || name.matches("^(math|string|table)\\.[A-Za-z]+$")
                || name.matches("^Events\\.[A-Za-z]+\\.(Add|Remove)$")) {
            // Function bodies and callback closures are visited separately, including deferred effects.
        } else if (UI_TYPES.stream().anyMatch(type -> name.startsWith(type + "."))) {
            add(Effect.PRESENTATION, call, "UI operation " + name);
        } else if (method && leaf.equals("DoParam") && "DisplayCategory".equals(constantString(argument(call, 0)))
                || method && leaf.equals("setDisplayCategory")) {
            add(Effect.PRESENTATION, call, "changes display category");
        } else if (name.equals("getActivatedMods") || name.startsWith("ScriptManager.instance.get") || method && menu(receiver) && leaf.startsWith("is")) {
            // Recognized read-only engine queries.
        } else {
            add(Effect.UNKNOWN, call, "call effect not proven: " + name);
        }
    }

    private static boolean derived(Exp expression) {
        return expression instanceof Exp.MethodCall call && call.name.equals("derive");
    }

    private static Properties vanillaCommands() {
        Properties commands = new Properties();
        try (var input = LuaAnalysis.class.getResourceAsStream("/vanilla-commands.properties")) {
            if (input != null) commands.load(input);
        } catch (java.io.IOException ignored) {
            // A missing catalog leaves commands unproven; it must never silently approve a custom handler.
        }
        return commands;
    }
}
