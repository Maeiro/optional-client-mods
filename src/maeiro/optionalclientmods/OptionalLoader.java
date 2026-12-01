package maeiro.optionalclientmods;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class OptionalLoader {
    public static final String POLICY = "OptionalClientModsPolicy_v1";
    private static Object attemptedEnvironment;
    private static final Properties REVIEWED_SHARED = reviewedShared();

    private OptionalLoader() {}

    @SuppressWarnings("unchecked")
    public static synchronized void load() {
        try {
            Class<?> client = Class.forName("zombie.network.GameClient");
            if (!client.getField("client").getBoolean(null)) return;
            Object instance = client.getField("instance").get(null);
            List<String> serverMods = (List<String>) client.getField("serverMods").get(instance);
            if (!serverAllows(serverMods)) return;
            Class<?> lua = Class.forName("zombie.Lua.LuaManager");
            Object environment = lua.getField("env").get(null);
            if (environment == attemptedEnvironment) return;
            attemptedEnvironment = environment;
            Class<?> fsClass = Class.forName("zombie.ZomboidFileSystem");
            Object fs = fsClass.getField("instance").get(null);
            Path settings = Path.of((String) fsClass.getMethod("getCacheDir").invoke(fs))
                    .resolve("Lua/OptionalClientMods.properties");
            Properties config = new Properties();
            if (Files.isRegularFile(settings)) {
                try (InputStream input = Files.newInputStream(settings)) { config.load(input); }
            }
            List<String> menuMods = new ArrayList<>();
            if (config.getProperty("mode", "active").equalsIgnoreCase("active")) {
                Class<?> activeMods = Class.forName("zombie.modding.ActiveMods");
                Object defaults = activeMods.getMethod("getById", String.class).invoke(null, "default");
                menuMods.addAll((List<String>) activeMods.getMethod("getMods").invoke(defaults));
            }
            List<String> selected = selectedMods(menuMods, config);
            List<String> report = new ArrayList<>();
            List<String> analysisReport = new ArrayList<>();
            report.add("Optional Client Mods - static Lua analysis, not a gameplay safety guarantee.");
            if (selected.isEmpty()) {
                Path status = settings.resolveSibling("OptionalClientMods-status.txt");
                Files.createDirectories(status.getParent());
                Files.writeString(status, "No optional mods selected.\n");
                Files.writeString(settings.resolveSibling("OptionalClientMods-analysis.txt"), "No optional mods selected.\n");
                log("No optional mods selected. Settings: " + settings);
                return;
            }
            Object core = Class.forName("zombie.core.Core").getMethod("getInstance").invoke(null);
            String version = (String) core.getClass().getMethod("getGameAndBuildVersion").invoke(core);
            if (!version.equals("42.22.2")) throw new IllegalStateException("Unsupported game version: " + version);
            Map<String, String> fileMap = (Map<String, String>) fsClass.getField("activeFileMap").get(fs);
            java.io.File vanillaUI = (java.io.File) fsClass.getMethod("getMediaFile", String.class).invoke(fs, "ui");
            Set<String> active = new LinkedHashSet<>();
            for (String id : serverMods) active.add(normalize(id));
            active.add("ZombieBuddy");
            Class<?> info = Class.forName("zombie.gameStates.ChooseGameInfo");
            Map<String, List<Asset>> plans = new LinkedHashMap<>();
            Map<String, String> mounted = new LinkedHashMap<>();
            for (String id : selected) {
                if (active.contains(id)) {
                    report.add(id + ": SERVER - normal server loading.");
                    continue;
                }
                try {
                    Object mod = info.getMethod("getAvailableModDetails", String.class).invoke(null, id);
                    if (mod == null) throw new IllegalStateException("Missing/unavailable mod: " + id);
                    Class<?> type = mod.getClass();
                    List<String> dependencies = (List<String>) type.getMethod("getRequire").invoke(mod);
                    if (dependencies != null) {
                        for (String dependency : dependencies) {
                            if (!active.contains(normalize(dependency))) {
                                throw new IllegalStateException(id + " needs " + dependency + "; select it earlier, or add it to server.");
                            }
                        }
                    }
                    List<String> incompatible = (List<String>) type.getMethod("getIncompatible").invoke(mod);
                    if (incompatible != null) {
                        for (String conflict : incompatible) {
                            if (active.contains(normalize(conflict)) || selected.contains(normalize(conflict))) {
                                throw new IllegalStateException(id + " is incompatible with " + conflict);
                            }
                        }
                    }
                    List<Path> roots = new ArrayList<>();
                    for (String method : List.of("getCommonDir", "getVersionDir")) {
                        String directory = (String) type.getMethod(method).invoke(mod);
                        if (directory != null) roots.add(Path.of(directory));
                    }
                    List<Asset> assets = plan(roots,
                            module -> moduleAvailable(module, fileMap, mounted),
                            detail -> analysisReport.add(id + ": " + detail));
                    Map<String, String> candidate = new LinkedHashMap<>();
                    for (Asset asset : assets) {
                        if (asset.virtualPath().startsWith("media/lua/shared/translate/")) continue;
                        if (mounted.containsKey(asset.virtualPath())
                                || conflicts(asset, fileMap.get(asset.virtualPath()), vanillaUI.toPath())) {
                            throw new IllegalStateException("Resource conflict: " + asset.virtualPath() + " in " + id);
                        }
                        candidate.put(asset.virtualPath(), asset.path().toString());
                    }
                    mounted.putAll(candidate);
                    plans.put(id, assets);
                    active.add(id);
                } catch (Exception rejected) {
                    String message = id + ": SKIPPED - " + rejected.getMessage();
                    report.add(message);
                    analysisReport.add(message);
                    log(message);
                }
            }
            // Validate each complete package before mounting it; one rejected mod does not discard the others.
            fileMap.putAll(mounted);
            for (Map.Entry<String, List<Asset>> entry : plans.entrySet()) {
                try {
                    loadTranslations(entry.getValue());
                    for (Asset asset : entry.getValue()) {
                        if (asset.virtualPath().endsWith(".lua")) {
                            List<String> loaded = (List<String>) lua.getField("loaded").get(null);
                            String script = asset.scriptPath();
                            if (loaded.stream().noneMatch(path -> path.replace('\\', '/').equalsIgnoreCase(script))) {
                                lua.getMethod("RunLua", String.class).invoke(null, script);
                            }
                        }
                    }
                    String message = entry.getKey() + ": DISPATCHED - " + entry.getValue().size() + " assets (check Lua errors).";
                    report.add(message);
                    log(message);
                } catch (Exception failed) {
                    String message = entry.getKey() + ": ERROR - " + failed;
                    report.add(message);
                    log(message);
                }
            }
            Path status = settings.resolveSibling("OptionalClientMods-status.txt");
            Files.createDirectories(status.getParent());
            Files.write(status, report);
            Files.write(settings.resolveSibling("OptionalClientMods-analysis.txt"), analysisReport);
            log("Inspection report: " + status);
        } catch (Exception error) {
            log("BLOCKED: " + error);
            error.printStackTrace();
        }
    }

    public static boolean serverAllows(List<String> mods) {
        return mods.stream().anyMatch(id -> normalize(id).equals(POLICY));
    }

    public static List<String> selection(String value) {
        Set<String> ids = new LinkedHashSet<>();
        for (String id : value.split(";")) {
            if (!id.isBlank()) ids.add(normalize(id.trim()));
        }
        return new ArrayList<>(ids);
    }

    public static List<String> selectedMods(List<String> menu, Properties config) {
        Set<String> selected = new LinkedHashSet<>();
        if (config.getProperty("mode", "active").equalsIgnoreCase("active")) {
            for (String id : menu) selected.add(normalize(id));
        }
        selected.addAll(selection(config.getProperty("mods", "")));
        selected.removeAll(selection(config.getProperty("exclude", "")));
        selected.removeAll(List.of("ZombieBuddy", "OptionalClientMods", POLICY));
        return new ArrayList<>(selected);
    }

    private static String normalize(String id) {
        return id.startsWith("\\") ? id.substring(1) : id;
    }

    public record Asset(String virtualPath, Path path) {
        public String scriptPath() {
            for (int index = 0; index < path.getNameCount(); index++) {
                if (path.getName(index).toString().equalsIgnoreCase("media")) {
                    return path.subpath(index, path.getNameCount()).toString().replace('\\', '/');
                }
            }
            throw new IllegalStateException("Missing media root: " + path);
        }
    }

    public static boolean conflicts(Asset asset, String existing, Path vanillaUI) throws Exception {
        if (existing == null) return false;
        return !((asset.virtualPath().startsWith("media/ui/") || asset.virtualPath().startsWith("media/textures/"))
                && asset.virtualPath().endsWith(".png")
                && Path.of(existing).toRealPath().startsWith(vanillaUI.toRealPath().getParent()));
    }

    @SuppressWarnings("unchecked")
    private static void loadTranslations(List<Asset> assets) throws Exception {
        Class<?> translator = Class.forName("zombie.core.Translator");
        Object currentLanguage = translator.getMethod("getLanguage").invoke(null);
        String language = ((String) currentLanguage.getClass().getMethod("name").invoke(currentLanguage)).toLowerCase(Locale.ROOT);
        Map<String, Map<String, String>> categories = (Map<String, Map<String, String>>)
                translator.getField("BY_NAME").get(null);
        for (String selected : new LinkedHashSet<>(List.of(language, "en"))) {
            for (Asset asset : assets) {
                String prefix = "media/lua/shared/translate/" + selected + "/";
                if (!asset.virtualPath().startsWith(prefix) || !asset.virtualPath().endsWith(".json")) continue;
                String category = asset.path().getFileName().toString().replaceFirst("\\.json$", "");
                Map<String, String> destination = categories.get(category);
                if (destination == null) continue;
                Object json = Class.forName("org.json.JSONObject").getConstructor(String.class)
                        .newInstance(Files.readString(asset.path()));
                Map<String, Object> entries = (Map<String, Object>) json.getClass().getMethod("toMap").invoke(json);
                for (var entry : entries.entrySet()) {
                    if (entry.getValue() instanceof String text) destination.putIfAbsent(entry.getKey(), text);
                }
            }
        }
    }

    public static List<Asset> plan(List<Path> roots) throws Exception {
        return plan(roots, module -> false, detail -> {});
    }

    public static List<Asset> plan(List<Path> roots, Predicate<String> externalModule, Consumer<String> evidence) throws Exception {
        Map<String, Asset> assets = new LinkedHashMap<>();
        for (Path root : roots) {
            if (!Files.exists(root)) continue;
            Path canonical = root.toRealPath();
            Path metadata = canonical.resolve("mod.info");
            if (Files.isRegularFile(metadata)) {
                String text = Files.readString(metadata);
                if (text.matches("(?s).*\\b(javaJarFile|javaPkgName|pack|tiledef)\\s*=.*")) {
                    throw new IllegalStateException("Java/texture packs/tile definitions need a dedicated adapter: " + root);
                }
            }
            Path media = canonical.resolve("media");
            if (!Files.isDirectory(media)) continue;
            try (var files = Files.walk(media)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    Path real = file.toRealPath();
                    if (!real.startsWith(canonical)) throw new IllegalStateException("Asset outside mod: " + file);
                    String relative = canonical.relativize(file).toString().replace('\\', '/');
                    String key = relative.toLowerCase(Locale.ROOT);
                    if (java.util.Arrays.stream(key.split("/")).anyMatch(part -> part.startsWith("."))) continue;
                    if ((key.startsWith("media/actiongroups/") || key.startsWith("media/animsets/"))
                            && key.endsWith(".txt")) continue;
                    if (key.startsWith("media/ui/") && key.endsWith(".psd")) continue;
                    boolean clientLua = key.startsWith("media/lua/client/") && key.endsWith(".lua");
                    boolean otherLua = (key.startsWith("media/lua/shared/") || key.startsWith("media/lua/server/")) && key.endsWith(".lua");
                    boolean uiImage = (key.startsWith("media/ui/") || key.startsWith("media/textures/")) && key.endsWith(".png");
                    boolean translation = key.startsWith("media/lua/shared/translate/")
                            && (key.endsWith(".json") || key.endsWith(".txt"));
                    if (!clientLua && !uiImage && !translation && !otherLua) {
                        throw new IllegalStateException("Unsupported asset (expected only client Lua/UI PNG): " + file);
                    }
                    assets.put(key, new Asset(key, real));
                }
            }
        }
        if (assets.isEmpty()) throw new IllegalStateException("No supported client UI assets found");
        PackageAnalysis.Review review = PackageAnalysis.inspect(new ArrayList<>(assets.values()), externalModule);
        evidence.accept("CLASSIFICATION: " + PackageAnalysis.classification(review));
        evidence.accept("ANALYSIS: " + review.scripts().size() + " Lua modules; "
                + review.dependencies().values().stream().mapToInt(List::size).sum() + " require edges");
        review.evidence().stream().limit(200).forEach(evidence);
        for (Asset asset : assets.values()) {
            boolean reviewedShared = asset.virtualPath().startsWith("media/lua/shared/") && asset.virtualPath().endsWith(".lua")
                    && REVIEWED_SHARED.containsKey(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(asset.path()))));
            String refusal = PackageAnalysis.refusal(review, asset, reviewedShared);
            if (refusal != null) throw new IllegalStateException(refusal);
        }
        return assets.values().stream().sorted(Comparator
                .comparingInt((Asset asset) -> asset.virtualPath().startsWith("media/lua/shared/") ? 0 : 1)
                .thenComparing(Asset::virtualPath)).toList();
    }

    private static boolean moduleAvailable(String module, Map<String, String> files, Map<String, String> optional) {
        String suffix = module.replace('\\', '/').toLowerCase(Locale.ROOT) + ".lua";
        return List.of("shared", "client").stream().anyMatch(folder -> {
            String path = "media/lua/" + folder + "/" + suffix;
            return files.containsKey(path) || optional.containsKey(path);
        });
    }

    private static Properties reviewedShared() {
        Properties reviewed = new Properties();
        try (InputStream input = OptionalLoader.class.getResourceAsStream("/reviewed-shared.properties")) {
            if (input != null) reviewed.load(input);
        } catch (java.io.IOException error) {
            log("Cannot read reviewed shared scripts: " + error);
        }
        return reviewed;
    }

    private static void log(String message) {
        System.out.println("[OptionalClientMods] " + message);
    }
}
