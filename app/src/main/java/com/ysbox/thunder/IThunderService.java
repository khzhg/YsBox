package com.ysbox.thunder;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/**
 * 迅雷插件跨进程接口。
 * <p>
 * 【为何不用 .aidl】
 * 本仓库构建机上的 {@code aidl} 可执行文件因 CPU 指令集不兼容直接 SIGILL（build-tools 30/36/37 全部如此），
 * 无法调用 AGP 的 aidl 编译任务。因此这里手写与 aidl 生成代码完全等价的
 * Proxy / Stub 序列化实现，接口语义一致，但不需要 aidl 工具链。
 * <p>
 * 【兼容约定】
 * 代码是“手写 AIDL”，语义与 .aidl 完全等价：
 * 同一个 IThunderService.aidl 保留在 {@code thunder-plugin/src/main/aidl} 仅作文档，不参与编译。
 * 若将来构建环境恢复 aidl，可直接切回 aidl 生成（接口签名一致，无需改业务代码）。
 * <p>
 * 【设计约定】
 * - 参数/返回值只用 int / boolean / String，不用 Parcelable（避免与宿主 bean 版本耦合）。
 * - 剧集列表用 JSON 字符串传输。
 */
public interface IThunderService extends IInterface {

    int getProtocolVersion() throws RemoteException;

    boolean isReady() throws RemoteException;

    String getUnavailableReason() throws RemoteException;

    String resolveSingle(String url, String savePath) throws RemoteException;

    String parseEpisodes(String url, String savePath) throws RemoteException;

    String playTorrent(String torrentPath, String parentPath, String name, int index) throws RemoteException;

    void stop() throws RemoteException;

    void release() throws RemoteException;

    abstract class Stub extends Binder implements IThunderService {

        private static final String DESCRIPTOR = "com.ysbox.thunder.IThunderService";

        static final int TRANSACTION_getProtocolVersion = IBinder.FIRST_CALL_TRANSACTION;
        static final int TRANSACTION_isReady = IBinder.FIRST_CALL_TRANSACTION + 1;
        static final int TRANSACTION_getUnavailableReason = IBinder.FIRST_CALL_TRANSACTION + 2;
        static final int TRANSACTION_resolveSingle = IBinder.FIRST_CALL_TRANSACTION + 3;
        static final int TRANSACTION_parseEpisodes = IBinder.FIRST_CALL_TRANSACTION + 4;
        static final int TRANSACTION_playTorrent = IBinder.FIRST_CALL_TRANSACTION + 5;
        static final int TRANSACTION_stop = IBinder.FIRST_CALL_TRANSACTION + 6;
        static final int TRANSACTION_release = IBinder.FIRST_CALL_TRANSACTION + 7;

        public Stub() {
            this.attachInterface(this, DESCRIPTOR);
        }

        public static IThunderService asInterface(IBinder obj) {
            if (obj == null) return null;
            IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
            if (iin instanceof IThunderService) return (IThunderService) iin;
            return new Proxy(obj);
        }

        @Override
        public IBinder asBinder() {
            return this;
        }

        @Override
        public boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            String descriptor = DESCRIPTOR;
            switch (code) {
                case INTERFACE_TRANSACTION: {
                    reply.writeString(descriptor);
                    return true;
                }
                case TRANSACTION_getProtocolVersion: {
                    data.enforceInterface(descriptor);
                    int result = this.getProtocolVersion();
                    reply.writeNoException();
                    reply.writeInt(result);
                    return true;
                }
                case TRANSACTION_isReady: {
                    data.enforceInterface(descriptor);
                    boolean result = this.isReady();
                    reply.writeNoException();
                    reply.writeInt(result ? 1 : 0);
                    return true;
                }
                case TRANSACTION_getUnavailableReason: {
                    data.enforceInterface(descriptor);
                    String result = this.getUnavailableReason();
                    reply.writeNoException();
                    reply.writeString(result);
                    return true;
                }
                case TRANSACTION_resolveSingle: {
                    data.enforceInterface(descriptor);
                    String url = data.readString();
                    String savePath = data.readString();
                    String result = this.resolveSingle(url, savePath);
                    reply.writeNoException();
                    reply.writeString(result);
                    return true;
                }
                case TRANSACTION_parseEpisodes: {
                    data.enforceInterface(descriptor);
                    String url = data.readString();
                    String savePath = data.readString();
                    String result = this.parseEpisodes(url, savePath);
                    reply.writeNoException();
                    reply.writeString(result);
                    return true;
                }
                case TRANSACTION_playTorrent: {
                    data.enforceInterface(descriptor);
                    String torrentPath = data.readString();
                    String parentPath = data.readString();
                    String name = data.readString();
                    int index = data.readInt();
                    String result = this.playTorrent(torrentPath, parentPath, name, index);
                    reply.writeNoException();
                    reply.writeString(result);
                    return true;
                }
                case TRANSACTION_stop: {
                    data.enforceInterface(descriptor);
                    this.stop();
                    reply.writeNoException();
                    return true;
                }
                case TRANSACTION_release: {
                    data.enforceInterface(descriptor);
                    this.release();
                    reply.writeNoException();
                    return true;
                }
                default:
                    return super.onTransact(code, data, reply, flags);
            }
        }

        private static class Proxy implements IThunderService {

            private final IBinder remote;

            Proxy(IBinder remote) {
                this.remote = remote;
            }

            @Override
            public IBinder asBinder() {
                return remote;
            }

            @Override
            public int getProtocolVersion() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_getProtocolVersion, data, reply, 0);
                    reply.readException();
                    return reply.readInt();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public boolean isReady() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_isReady, data, reply, 0);
                    reply.readException();
                    return reply.readInt() != 0;
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public String getUnavailableReason() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_getUnavailableReason, data, reply, 0);
                    reply.readException();
                    return reply.readString();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public String resolveSingle(String url, String savePath) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeString(url);
                    data.writeString(savePath);
                    remote.transact(TRANSACTION_resolveSingle, data, reply, 0);
                    reply.readException();
                    return reply.readString();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public String parseEpisodes(String url, String savePath) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeString(url);
                    data.writeString(savePath);
                    remote.transact(TRANSACTION_parseEpisodes, data, reply, 0);
                    reply.readException();
                    return reply.readString();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public String playTorrent(String torrentPath, String parentPath, String name, int index) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeString(torrentPath);
                    data.writeString(parentPath);
                    data.writeString(name);
                    data.writeInt(index);
                    remote.transact(TRANSACTION_playTorrent, data, reply, 0);
                    reply.readException();
                    return reply.readString();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public void stop() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_stop, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public void release() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_release, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }
        }
    }
}
