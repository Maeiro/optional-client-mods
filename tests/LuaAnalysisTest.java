import maeiro.optionalclientmods.*;
import java.nio.file.*;
import java.util.*;
import static maeiro.optionalclientmods.LuaAnalysis.Effect;

public class LuaAnalysisTest {
    public static void main(String[] args) throws Exception {
        check(LuaAnalysis.inspect("local menu = MainScreen; menu.instance.resetLua = replacement").has(Effect.MENU), "menu alias write");
        check(LuaAnalysis.inspect("local menu = MainScreen; function menu:setBottomPanelVisible() end").has(Effect.MENU), "menu alias function replacement");
        check(LuaAnalysis.inspect("local send = sendClientCommand; send('MyMod', 'Spawn', {})").has(Effect.SERVER), "network function alias");
        check(LuaAnalysis.inspect("local send=sendClientCommand; pcall(send,'MyMod','Spawn',{})").has(Effect.SERVER), "network alias through protected call");
        check(LuaAnalysis.inspect("local m=MainScreen; rawset(m,'setBottomPanelVisible',replacement)").has(Effect.MENU), "indirect menu write");
        check(LuaAnalysis.inspect("local f=MainScreen.setBottomPanelVisible; f(MainScreen,true)").has(Effect.MENU), "menu function alias call");
        check(LuaAnalysis.inspect("local M = 'MyMod'; sendClientCommand(M, 'Spawn', {})").has(Effect.SERVER), "constant command module");
        check(!LuaAnalysis.inspect("local m = 'stove'; sendClientCommand(m, 'setOvenParamsAndToggle', {})").has(Effect.SERVER), "installed vanilla handler recognized");
        check(LuaAnalysis.inspect("local function later() sendClientCommand('MyMod','Spawn',{}) end; Events.OnGameStart.Add(later)").has(Effect.SERVER), "deferred callback effects");
        check(LuaAnalysis.inspect("require(userSelectedModule)").has(Effect.DYNAMIC), "dynamic import inconclusive");
        check(LuaAnalysis.inspect("local compile = loadstring; compile(config)").has(Effect.DYNAMIC), "dynamic compiler alias");
        check(LuaAnalysis.inspect("local x = _G[dynamicName]; x()").has(Effect.UNKNOWN), "unresolved indexed dispatch");
        check(!LuaAnalysis.inspect("local f=function() return 'text' end; f()").has(Effect.UNKNOWN), "local function call resolved");
        check(LuaAnalysis.inspect("local function f(sendClientCommand) sendClientCommand('x') end").has(Effect.UNKNOWN), "shadowed global is not assumed to be the engine API");
        check(!LuaAnalysis.inspect("-- sendClientCommand('Bad')\nreturn {text='MainScreen.foo = 1'}").has(Effect.SERVER), "comments and strings are data");
        check(LuaAnalysis.inspect("if then broken").has(Effect.DYNAMIC), "syntax failure is inconclusive");
        check(!LuaAnalysis.inspect("local cfg={}; cfg.label='Label'; return cfg").has(Effect.UNKNOWN), "own data table writes");
        check(!LuaAnalysis.inspect("local M={}; function M.label(v) return tostring(v) end; M.label(1); return M").has(Effect.UNKNOWN), "functions on a local module table");
        check(!LuaAnalysis.inspect("local loadstring=function() return 'text' end; loadstring()").has(Effect.DYNAMIC), "shadowed compiler name is not engine code generation");
        check(LuaAnalysis.inspect("local f=function() end; f=unknownCallback; f()").has(Effect.UNKNOWN), "reassigned function loses its previous proof");
        check(!LuaAnalysis.inspect("self:addItem('UI choice')").has(Effect.SERVER), "unknown addItem receiver is not an inventory proof");
        check(LuaAnalysis.inspect("getPlayer():getInventory():AddItem('Base.Axe')").has(Effect.SERVER), "known inventory mutation");
        check(LuaAnalysis.inspect("MyAction=ISBaseTimedAction:derive('MyAction'); function MyAction:complete() end").has(Effect.SERVER), "new server completion type");
        check(!LuaAnalysis.inspect("local Summary=ISBaseTimedAction:derive('Summary'); function Summary:perform() end").has(Effect.SERVER), "local summary context remains inconclusive");

        Path root = Files.createTempDirectory("optional-novel-mod-");
        Path shared = root.resolve("media/lua/shared/NovelLabels.lua");
        Path client = root.resolve("media/lua/client/NovelUI.lua");
        Files.createDirectories(shared.getParent()); Files.createDirectories(client.getParent());
        Files.writeString(shared, "return {title='Independent new mod'}");
        Files.writeString(client, "local labels=require 'NovelLabels'; print(labels.title)");
        var assets = OptionalLoader.plan(List.of(root));
        var review = PackageAnalysis.inspect(assets, module -> false);
        check(review.dependencies().get("media/lua/client/novelui.lua").contains("media/lua/shared/novellabels.lua"), "internal require graph");
        check(assets.size() == 2, "novel mod accepted without name or hash registration");
        Files.writeString(shared, "sendClientCommand('NovelServerMod','Act',{})");
        try {
            OptionalLoader.plan(List.of(root));
            throw new AssertionError("dependency's server effect must reject the package");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("novellabels.lua") && expected.getMessage().contains("server handler"), "evidence identifies dependency and effect");
        }
        System.out.println("PASS: AST aliases/scopes, callbacks, network effects, dynamic code, require graph and unnamed new-mod classification.");
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
