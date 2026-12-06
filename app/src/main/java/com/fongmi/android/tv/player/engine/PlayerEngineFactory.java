package com.fongmi.android.tv.player.engine;
import static com.fongmi.android.tv.player.engine.PlayerEngine.Type.EXO;
import androidx.media3.common.Player;
import com.fongmi.android.tv.player.exo.ExoPlayerEngine;
import com.fongmi.android.tv.player.media.PlaySpec;
public final class PlayerEngineFactory {
    public static PlayerEngine create(int decode, Player.Listener listener) {
        return create(decode, preferred(), listener);
    }
    public static PlayerEngine create(int decode, PlaySpec spec, Player.Listener listener) {
        return create(decode, preferred(), listener);
    }
    /** 用户首选引擎类型：MPV 仅在设备支持且有插件时生效，否则回退 EXO。 */
    private static PlayerEngine.Type preferred() {
        return com.fongmi.android.tv.setting.PlayerSetting.isMpv()
                && com.fongmi.android.tv.player.plugin.EnginePlugin.isSupported()
                ? PlayerEngine.Type.MPV : EXO;
    }
    public static PlayerEngine create(int decode, PlayerEngine.Type type, Player.Listener listener) {
        if (type == PlayerEngine.Type.MPV) {
            PlayerEngine plugin = com.fongmi.android.tv.player.plugin.EnginePlugin.createEngine(
                    com.fongmi.android.tv.App.get(), decode, listener);
            if (plugin != null) return plugin;
        }
        return new ExoPlayerEngine(decode, listener);
    }
    public static boolean matches(PlayerEngine engine, PlaySpec spec) {
        return engine != null && engine.getType() == EXO;
    }
}
