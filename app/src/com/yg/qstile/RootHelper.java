package com.yg.qstile;

import android.os.IBinder;

import java.lang.reflect.Method;

/**
 * 由 app_process(root) 运行的特权助手。
 *  - 查询: 参数 ["q", subId]  -> 打印 "FIVEG_ON=0/1"
 *  - 切换: 参数 [subId, "0/1"] -> 调 ITelephony 切 NR 位
 * Android 12+ 用 getAllowedNetworkTypesForReason / setAllowedNetworkTypesForReason(,reason,bitmask)
 *
 * 为什么能跑：Magisk 的 su 把此进程提升为 uid0（context u:r:magisk:s0），
 * 通过 ServiceManager 拿到 "phone" 服务后，即可调用带 MODIFY_PHONE_STATE 保护的方法。
 */
public class RootHelper {
    private static final long NR_BIT = 0x80000L; // NR(5G) allowed-network-type 位掩码
    private static final int REASON = 0;          // ALLOWED_NETWORK_TYPES_REASON_USER

    public static void main(String[] args) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Method getService = sm.getMethod("getService", String.class);
            IBinder binder = (IBinder) getService.invoke(null, "phone");
            Class<?> itc = Class.forName("com.android.internal.telephony.ITelephony");
            Class<?> stub = Class.forName("com.android.internal.telephony.ITelephony$Stub");
            Method asInterface = stub.getMethod("asInterface", IBinder.class);
            Object telephony = asInterface.invoke(null, binder);

            if (args.length >= 1 && "q".equals(args[0])) {
                int subId = Integer.parseInt(args[1]);
                Method getAll = itc.getMethod("getAllowedNetworkTypesForReason", int.class, int.class);
                Object curObj = getAll.invoke(telephony, subId, REASON);
                long cur = ((Long) curObj).longValue();
                System.out.println("FIVEG_ON=" + (((cur & NR_BIT) != 0) ? 1 : 0));
                System.exit(0);
                return;
            }

            int subId = Integer.parseInt(args[0]);
            boolean enable = args.length > 1 && "1".equals(args[1]);
            Method getAll = itc.getMethod("getAllowedNetworkTypesForReason", int.class, int.class);
            Object curObj = getAll.invoke(telephony, subId, REASON);
            long cur = ((Long) curObj).longValue();
            long nv = enable ? (cur | NR_BIT) : (cur & ~NR_BIT);
            Method setAll = itc.getMethod("setAllowedNetworkTypesForReason", int.class, int.class, long.class);
            Object ok = setAll.invoke(telephony, subId, REASON, Long.valueOf(nv));
            System.out.println("SET=" + ok + " mask=" + nv);
            System.exit(0);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(3);
        }
    }
}
