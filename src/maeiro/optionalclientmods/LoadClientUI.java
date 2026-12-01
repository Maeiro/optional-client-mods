package maeiro.optionalclientmods;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "zombie.Lua.LuaManager", methodName = "LoadDirBase", strictMatch = true)
public class LoadClientUI {
    @Patch.OnExit
    public static void exit() {
        OptionalLoader.load();
    }
}
