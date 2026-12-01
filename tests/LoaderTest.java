import maeiro.optionalclientmods.OptionalLoader;
import maeiro.optionalclientmods.LuaInspection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

public class LoaderTest {
    public static void main(String[] args) throws Exception {
        check(!OptionalLoader.serverAllows(List.of("OtherMod")), "server opt-in required");
        check(OptionalLoader.serverAllows(List.of("\\OptionalClientModsPolicy_v1")), "B42 ID normalization");
        check(OptionalLoader.selection(" CleanHotBar ;\\Other;CleanHotBar;;").equals(List.of("CleanHotBar", "Other")), "selection and order");
        check(OptionalLoader.selection("").isEmpty(), "vanilla choice");
        check(!LuaInspection.changesMenu("media/lua/client/ui.lua", "-- MainScreen.foo = 1\nlocal label = 'MainScreen.foo = 1'"), "ignore comments and string contents");
        check(!LuaInspection.changesMenu("media/lua/client/ui.lua", "--[=[ MainScreen.foo = 1 ]=]\nlocal label = [[function MainScreen:broken()]]"), "ignore long comments and strings");
        check(!LuaInspection.changesMenu("media/lua/client/ui.lua", "if MainScreen and MainScreen.instance then return MainScreen.instance:isVisible() end"), "pause-menu visibility reads are allowed");
        check(!LuaInspection.changesMenu("media/lua/client/ui.lua", "Events.OnMainMenuEnter.Add(refreshColorPreview)"), "menu event alone does not imply menu replacement");
        check(LuaInspection.changesMenu("media/lua/client/ui.lua", "function MainScreen:setBottomPanelVisible() end"), "menu overrides remain blocked");
        check(LuaInspection.changesMenu("media/lua/client/ui.lua", "MainScreen['setBottomPanelVisible'] = replacement"), "indexed menu replacement blocked");
        Properties automatic = new Properties();
        automatic.setProperty("mods", "Extra;MenuUI");
        automatic.setProperty("exclude", "DisabledUI");
        check(OptionalLoader.selectedMods(List.of("ZombieBuddy", "OptionalClientMods", "MenuUI", "DisabledUI"), automatic)
                .equals(List.of("MenuUI", "Extra")), "automatic local selection, exclusions and deduplication");
        Properties manual = new Properties();
        manual.setProperty("mode", "manual");
        check(OptionalLoader.selectedMods(List.of("MenuUI"), manual).isEmpty(), "manual vanilla opt-out");
        Path root = Files.createTempDirectory("optional-ui-test-");
        Path common = root.resolve("common");
        Path version = root.resolve("42");
        write(common.resolve("media/lua/client/ui.lua"), "return 1");
        write(common.resolve("media/ui/MyUI/icon.png"), "image fixture");
        write(common.resolve("media/.git/index"), "development metadata");
        write(version.resolve("media/lua/client/ui.lua"), "return 2");
        var assets = OptionalLoader.plan(List.of(common, version));
        check(assets.size() == 2, "version overrides common");
        check(assets.get(0).path().equals(version.resolve("media/lua/client/ui.lua").toRealPath()), "selected version precedence");
        check(OptionalLoader.plan(List.of(root.resolve("absent-common"), version)).size() == 1, "optional absent common directory");
        var mixedCase = new OptionalLoader.Asset("media/lua/client/lib/mywidget.lua", Path.of("mod/media/lua/client/Lib/MyWidget.lua"));
        check(mixedCase.scriptPath().equals("media/lua/client/Lib/MyWidget.lua"), "preserve Lua require cache key casing");
        Path vanillaUI = root.resolve("vanilla/media/ui");
        Path vanillaIcon = vanillaUI.resolve("sidebar/icon.png");
        write(vanillaIcon, "vanilla image");
        var icon = new OptionalLoader.Asset("media/ui/sidebar/icon.png", common.resolve("media/ui/MyUI/icon.png"));
        check(!OptionalLoader.conflicts(icon, vanillaIcon.toString(), vanillaUI), "vanilla UI icon replacement");
        check(OptionalLoader.conflicts(icon, icon.path().toString(), vanillaUI), "server mod UI replacement rejected");
        check(OptionalLoader.conflicts(assets.get(0), assets.get(0).path().toString(), vanillaUI), "Lua collision rejected");
        Path shared = common.resolve("media/lua/shared/gameplay.lua");
        write(shared, "return 3");
        check(!OptionalLoader.plan(List.of(common)).isEmpty(), "pure shared data recognized without a reviewed hash");
        write(shared, "sendClientCommand('CustomMod', 'Spawn', {})");
        rejects(List.of(common), "custom network command rejection");
        Files.delete(shared);
        Path animation = common.resolve("media/AnimSets/gameplay.xml");
        write(animation, "<animation />");
        rejects(List.of(common), "animation rejection");
        Files.delete(animation);
        Path menu = common.resolve("media/lua/client/MenuExtension.lua");
        write(menu, "Events.OnMainMenuEnter.Add(function() MainScreen.instance:show() end)");
        rejects(List.of(common), "main menu lifecycle rejection");
        write(menu, "require \"OptionScreens/WorkshopSubmitScreen\"");
        rejects(List.of(common), "menu import rejection");
        Files.delete(menu);
        write(common.resolve("mod.info"), "id=Test\njavaJarFile=anything.jar\n");
        rejects(List.of(common), "Java rejection");
        write(common.resolve("mod.info"), "id=Test\n");
        Path gameplay = common.resolve("media/scripts/items.txt");
        write(gameplay, "module Base {}");
        rejects(List.of(common), "item registry rejection");
        var installed = OptionalLoader.plan(List.of(Path.of(args[0], "common"), Path.of(args[0], "42.15")));
        check(installed.stream().filter(a -> a.virtualPath().endsWith(".lua")).count() == 18, "installed CleanHotBar payload");
        System.out.println("PASS: opt-in, selection, order, common/version overlay, shared/Java/items rejection, installed CleanHotBar inspection.");
    }

    private static void write(Path path, String value) throws Exception {
        Files.createDirectories(path.getParent());
        Files.writeString(path, value);
    }

    private static void rejects(List<Path> roots, String label) throws Exception {
        try {
            OptionalLoader.plan(roots);
        } catch (IllegalStateException expected) { return; }
        throw new AssertionError(label);
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
