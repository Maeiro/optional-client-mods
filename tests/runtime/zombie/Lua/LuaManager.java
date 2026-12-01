package zombie.Lua;
import java.util.ArrayList;
import java.util.List;
public class LuaManager {
    public static Object env = new Object();
    public static final List<String> executed = new ArrayList<>();
    public static final List<String> loaded = new ArrayList<>();
    public static Object RunLua(String file) { executed.add(file); loaded.add(file); return null; }
}
