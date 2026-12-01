package zombie.core;
import java.util.Map;
public class Translator {
    public enum Language { EN }
    public static Language getLanguage() { return Language.EN; }
    public static final Map<String, Map<String, String>> BY_NAME = Map.of();
}
