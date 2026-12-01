package zombie.modding;
import java.util.ArrayList;
public class ActiveMods {
    private static final ActiveMods defaults = new ActiveMods();
    private final ArrayList<String> mods = new ArrayList<>();
    public static ActiveMods getById(String id) { return defaults; }
    public ArrayList<String> getMods() { return mods; }
}
