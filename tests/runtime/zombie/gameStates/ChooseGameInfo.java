package zombie.gameStates;
import java.nio.file.Path;
import java.util.List;
public class ChooseGameInfo {
    public static Path root;
    public static Path broken;
    public static Mod getAvailableModDetails(String id) {
        if (id.equals("CleanHotBar")) return new Mod(root);
        if (id.equals("BrokenUI")) return new Mod(broken);
        return null;
    }
    public static class Mod {
        private final Path directory;
        public Mod(Path directory) { this.directory = directory; }
        public String getCommonDir() { return directory.resolve("common").toString(); }
        public String getVersionDir() { return directory.resolve("42.15").toString(); }
        public List<String> getRequire() { return List.of(); }
        public List<String> getIncompatible() { return List.of(); }
    }
}
