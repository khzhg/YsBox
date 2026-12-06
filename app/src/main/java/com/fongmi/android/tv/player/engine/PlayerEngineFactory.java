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
        return EXO; // MPV 引擎已移除，仅通过插件市场提供，播放固定 EXO
    }
    public static PlayerEngine create(int decode, PlayerEngine.Type type, Player.Listener listener) {
        // MPV 引擎已从宿主移除，即使请求 MPV 也回退 EXO
        // （MPV 现在只作为插件市场的可下载包存在）
        return new ExoPlayerEngine(decode, listener);
    }
    public static boolean matches(PlayerEngine engine, PlaySpec spec) {
        return engine != null && engine.getType() == EXO;
    }
}
