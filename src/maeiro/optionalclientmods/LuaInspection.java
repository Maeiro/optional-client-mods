package maeiro.optionalclientmods;

public final class LuaInspection {
    private LuaInspection() {}

    public static boolean changesMenu(String path, String source) {
        return path.startsWith("media/lua/client/optionscreens/")
                || LuaAnalysis.inspect(source).has(LuaAnalysis.Effect.MENU);
    }
}
