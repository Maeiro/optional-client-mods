import maeiro.optionalclientmods.OptionalLoader;
import zombie.ZomboidFileSystem;
import zombie.network.GameClient;
import zombie.Lua.LuaManager;
import zombie.gameStates.ChooseGameInfo;
import zombie.modding.ActiveMods;
import java.nio.file.Files;
import java.nio.file.Path;

public class RuntimeTest {
    public static void main(String[] args) throws Exception {
        var fs = ZomboidFileSystem.instance;
        ZomboidFileSystem.cache = Files.createTempDirectory("optional-runtime-test-");
        ChooseGameInfo.root = Path.of(args[0]);
        ChooseGameInfo.broken = ZomboidFileSystem.cache.resolve("BrokenUI");
        Files.createDirectories(ChooseGameInfo.broken.resolve("common/media/lua/client"));
        Files.createDirectories(ChooseGameInfo.broken.resolve("common/media/scripts"));
        Files.createDirectories(ChooseGameInfo.broken.resolve("42.15"));
        Files.writeString(ChooseGameInfo.broken.resolve("common/media/lua/client/broken.lua"), "return 1");
        Files.writeString(ChooseGameInfo.broken.resolve("common/media/scripts/items.txt"), "module Base {}");
        Files.createDirectories(ZomboidFileSystem.cache.resolve("Lua"));
        Files.writeString(ZomboidFileSystem.cache.resolve("Lua/OptionalClientMods.properties"), "mode=active\nmods=\n");
        ActiveMods.getById("default").getMods().addAll(java.util.List.of("MissingOptional", "BrokenUI", "CleanHotBar"));
        Path icon = ZomboidFileSystem.cache.resolve("vanilla/media/ui/sidebar/128/HandMain_Off_128.png");
        Files.createDirectories(icon.getParent());
        Files.writeString(icon, "vanilla fixture");
        fs.activeFileMap.put("media/ui/sidebar/128/handmain_off_128.png", icon.toString());
        LuaManager.loaded.add("MEDIA/LUA/CLIENT/hotbar/chbconfig.lua");
        OptionalLoader.load();
        check(LuaManager.executed.isEmpty(), "server permission gate");
        GameClient.instance.serverMods.add(OptionalLoader.POLICY);
        OptionalLoader.load();
        check(LuaManager.executed.size() == 17, "already-required script skipped despite different casing");
        check(fs.activeFileMap.values().stream().anyMatch(s -> s.contains("CleanHotBar")), "mounted optional assets");
        check(fs.activeFileMap.keySet().stream().noneMatch(s -> s.contains("/translate/")), "vanilla translation files preserved");
        check(fs.activeFileMap.keySet().stream().noneMatch(s -> s.contains("broken")), "rejected package leaves no mounted assets");
        OptionalLoader.load();
        check(LuaManager.executed.size() == 17, "duplicate callback guard");
        LuaManager.env = new Object();
        LuaManager.loaded.clear();
        fs.activeFileMap.clear();
        OptionalLoader.load();
        check(LuaManager.executed.size() == 35, "reconnect with a new Lua environment");
        check(GameClient.instance.serverMods.size() == 1, "server mod list preserved");
        String report = Files.readString(ZomboidFileSystem.cache.resolve("Lua/OptionalClientMods-status.txt"));
        check(report.contains("MissingOptional: SKIPPED") && report.contains("BrokenUI: SKIPPED") && report.contains("CleanHotBar: DISPATCHED"),
                "individual failures do not block compatible packages; persistent report");
        String analysis = Files.readString(ZomboidFileSystem.cache.resolve("Lua/OptionalClientMods-analysis.txt"));
        check(analysis.contains("CLASSIFICATION:") && analysis.contains("-> require "), "AST classification and module graph report saved");
        System.out.println("PASS: simulated runtime dispatch, version API, vanilla icon replacement, server consent and reconnect.");
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
