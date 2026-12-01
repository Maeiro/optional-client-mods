package zombie.network;
import java.util.ArrayList;
public class GameClient {
    public static boolean client = true;
    public static final GameClient instance = new GameClient();
    public final ArrayList<String> serverMods = new ArrayList<>();
}
