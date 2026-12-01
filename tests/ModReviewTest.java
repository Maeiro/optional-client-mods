import maeiro.optionalclientmods.OptionalLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class ModReviewTest {
    public static void main(String[] args) throws Exception {
        Path workshop = Path.of(args[0]);
        accepts(workshop.resolve("3739168410/mods/Obvious_Skill_Tapes"), "42");
        accepts(workshop.resolve("3470659758/mods/TheShortcut"), "42.14");
        accepts(workshop.resolve("2313387159/mods/BetterSorting"), "42");
        rejects(workshop.resolve("3502080466/mods/Neat_Crafting"), "42.13");
        rejects(workshop.resolve("3536052310/mods/Neat_Building"), "42.22");
        rejects(workshop.resolve("3635591071/mods/RealisticDashboardAndGauges"), "42");
        rejects(workshop.resolve("3423660713/mods/ModLoadOrderSorter_b42"), "42.0");
        rejects(workshop.resolve("3077900375/mods/chuckleberryModdingAlertSystem"), "42.0");
        Path temporary = Files.createTempDirectory("optional-reviewed-shared-");
        Path source = workshop.resolve("3470659758/mods/TheShortcut/42.14/media/lua/shared/TS_ShortcutFixMarker.lua");
        Path target = temporary.resolve("media/lua/shared/TS_ShortcutFixMarker.lua");
        Files.createDirectories(target.getParent());
        Files.copy(source, target);
        OptionalLoader.plan(List.of(temporary));
        Files.writeString(target, Files.readString(target) + "\nsendClientCommand('CustomMod', 'Spawn', {})\n");
        try {
            OptionalLoader.plan(List.of(temporary));
            throw new AssertionError("changed shared code must require another review");
        } catch (IllegalStateException expected) { }
        System.out.println("PASS: six installed mod reviews, menu crash regressions and changed shared-script rejection.");
    }

    private static void accepts(Path root, String version) throws Exception {
        var assets = OptionalLoader.plan(List.of(root.resolve("common"), root.resolve(version)));
        if (assets.isEmpty()) throw new AssertionError(root);
        if (root.getFileName().toString().equals("BetterSorting")
                && !assets.get(0).virtualPath().startsWith("media/lua/shared/")) {
            throw new AssertionError("shared modules must load before client callbacks");
        }
    }

    private static void rejects(Path root, String version) throws Exception {
        try {
            OptionalLoader.plan(List.of(root.resolve("common"), root.resolve(version)));
        } catch (IllegalStateException expected) { return; }
        throw new AssertionError("Expected unsupported multiplayer/menu content: " + root);
    }
}
