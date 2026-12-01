package zombie.core;
public class Core {
    public static String version = "42.22.2";
    private static final Core instance = new Core();
    public static Core getInstance() { return instance; }
    public String getGameAndBuildVersion() { return version; }
    public String getGameVersion() { return "42.22"; }
}
