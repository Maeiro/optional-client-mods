package zombie;
import java.io.File;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
public class ZomboidFileSystem {
    public static final ZomboidFileSystem instance = new ZomboidFileSystem();
    public static Path cache;
    public final Map<String, String> activeFileMap = new LinkedHashMap<>();
    public String getCacheDir() { return cache.toString(); }
    public File getMediaFile(String path) { return cache.resolve("vanilla/media").resolve(path).toFile(); }
}
