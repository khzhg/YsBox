package com.fongmi.android.tv.player.engine;

import static com.fongmi.android.tv.player.engine.PlayerEngine.Type.EXO;
import static com.fongmi.android.tv.player.engine.PlayerEngine.Type.MPV;

import androidx.media3.common.Player;

import com.fongmi.android.tv.player.exo.ExoPlayerEngine;
import com.fongmi.android.tv.player.media.PlaySpec;
import com.fongmi.android.tv.setting.PlayerSetting;

public final class PlayerEngineFactory {

    public static PlayerEngine create(int decode, Player.Listener listener) {
        return create(decode, preferred(), listener);
    }

    public static PlayerEngine create(int decode, PlaySpec spec, Player.Listener listener) {
        return create(decode, preferred(), listener);
    }

    /** 用户首选引擎类型：MPV 仅在插件已安装时可用，否则回退 EXO。 */
    private static PlayerEngine.Type preferred() {
        return PlayerSetting.isMpv() ? MPV : EXO;
    }

    public static PlayerEngine create(int decode, PlayerEngine.Type type, Player.Listener listener) {
        if (type == MPV && PlayerSetting.isMpvPluginInstalled()) {
            try {
                return new MpvPlayerEngine(decode, listener);
            } catch (Throwable e) {
                // MPV 引擎初始化失败时回退 EXO，保证播放不中断
                return new ExoPlayerEngine(decode, listener);
            }
        }
        return new ExoPlayerEngine(decode, listener);
    }

    public static boolean matches(PlayerEngine engine, PlaySpec spec) {
        return engine != null && engine.getType() == preferred();
    }
}