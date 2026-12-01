package maeiro.optionalclientmods;

import java.nio.file.Files;
import java.util.*;
import java.util.function.Predicate;
import static maeiro.optionalclientmods.LuaAnalysis.Effect;

public final class PackageAnalysis {
    public record Review(Map<String, LuaAnalysis.Result> scripts, Map<String, List<String>> dependencies, List<String> evidence) {}
    private PackageAnalysis() {}

    public static Review inspect(List<OptionalLoader.Asset> assets, Predicate<String> externalModule) throws Exception {
        Map<String, LuaAnalysis.Result> scripts = new LinkedHashMap<>();
        Map<String, List<String>> dependencies = new LinkedHashMap<>();
        List<String> evidence = new ArrayList<>();
        for (OptionalLoader.Asset asset : assets) {
            if (!asset.virtualPath().endsWith(".lua")) continue;
            LuaAnalysis.Result result = LuaAnalysis.inspect(Files.readString(asset.path()));
            scripts.put(asset.virtualPath(), result);
        }
        for (var entry : scripts.entrySet()) {
            String file = entry.getKey();
            LuaAnalysis.Result result = entry.getValue();
            List<String> imports = new ArrayList<>();
            for (String module : result.requires()) {
                String suffix = module.replace('\\', '/').toLowerCase(Locale.ROOT) + ".lua";
                String target = scripts.keySet().stream()
                        .filter(name -> name.equals("media/lua/shared/" + suffix) || name.equals("media/lua/client/" + suffix))
                        .findFirst().orElse(null);
                if (target != null) imports.add(target);
                else if (!externalModule.test(module)) imports.add("UNRESOLVED:" + module);
                else imports.add("ENGINE:" + module);
            }
            dependencies.put(file, List.copyOf(imports));
            for (LuaAnalysis.Finding finding : result.findings()) {
                evidence.add(file + ":" + finding.line() + " [" + finding.effect() + "] " + finding.reason());
            }
            for (String target : imports) evidence.add(file + " -> require " + target);
        }
        return new Review(Collections.unmodifiableMap(scripts), Collections.unmodifiableMap(dependencies), List.copyOf(evidence));
    }

    public static String refusal(Review review, OptionalLoader.Asset asset, boolean reviewedShared) {
        String file = asset.virtualPath();
        LuaAnalysis.Result result = review.scripts().get(file);
        if (result == null) return null;
        if (file.startsWith("media/lua/server/")) return "SERVER: server companion " + file;
        if (file.startsWith("media/lua/client/optionscreens/")) return "MENU: menu lifecycle module " + file;
        for (Effect effect : List.of(Effect.MENU, Effect.SERVER, Effect.DYNAMIC)) {
            Optional<LuaAnalysis.Finding> finding = result.findings().stream().filter(f -> f.effect() == effect).findFirst();
            if (finding.isPresent()) return effect + ": " + file + ":" + finding.get().line() + " " + finding.get().reason();
        }
        if (file.startsWith("media/lua/shared/") && !reviewedShared) {
            if (!result.sharedCandidate()) {
                LuaAnalysis.Finding finding = result.findings().stream().filter(f -> f.effect() == Effect.UNKNOWN).findFirst().orElseThrow();
                return "INCONCLUSIVE: " + file + ":" + finding.line() + " " + finding.reason();
            }
            for (String dependency : review.dependencies().get(file)) {
                if (dependency.startsWith("UNRESOLVED:")) return "INCONCLUSIVE: " + file + " -> " + dependency;
            }
        }
        return null;
    }

    public static String classification(Review review) {
        long unresolved = review.scripts().values().stream().flatMap(result -> result.findings().stream())
                .filter(finding -> finding.effect() == Effect.UNKNOWN).count();
        unresolved += review.dependencies().values().stream().flatMap(List::stream)
                .filter(dependency -> dependency.startsWith("UNRESOLVED:")).count();
        if (review.scripts().values().stream().anyMatch(result -> result.has(Effect.SERVER))) return "SERVER_DEPENDENCY";
        if (review.scripts().values().stream().anyMatch(result -> result.has(Effect.MENU))) return "MENU_LIFECYCLE";
        if (review.scripts().values().stream().anyMatch(result -> result.has(Effect.DYNAMIC))) return "INCONCLUSIVE_DYNAMIC";
        if (unresolved > 0) return "CLIENT_CANDIDATE; " + unresolved + " unresolved effects (compatibility is not proven)";
        return "LOCAL_DATA_OR_UI_CANDIDATE";
    }
}
