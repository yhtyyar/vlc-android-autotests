package org.videolan.vlc.kaspresso.utils

import android.os.Debug
import android.os.Process
import android.os.SystemClock
import java.io.File

/** The process of the app at one moment. The tests run in the same process, so their share is in here too. */
class ResourceSample private constructor(
    val atMs: Long,
    val cpuMs: Long,
    val pssKb: Long,
    val javaHeapKb: Long,
    val nativeHeapKb: Long,
    val threads: Int,
    val fileDescriptors: Int,
    val gcCount: Long,
    val gcTimeMs: Long
) {
    companion object {
        fun take(): ResourceSample {
            val runtime = Runtime.getRuntime()
            return ResourceSample(
                atMs = SystemClock.elapsedRealtime(),
                cpuMs = Process.getElapsedCpuTime(),
                pssKb = Debug.getPss(),
                javaHeapKb = (runtime.totalMemory() - runtime.freeMemory()) / 1024,
                nativeHeapKb = Debug.getNativeHeapAllocatedSize() / 1024,
                threads = File("/proc/self/task").list()?.size ?: -1,
                fileDescriptors = File("/proc/self/fd").list()?.size ?: -1,
                gcCount = Debug.getRuntimeStat("art.gc.gc-count").toLongOrNull() ?: 0,
                gcTimeMs = Debug.getRuntimeStat("art.gc.gc-time").toLongOrNull() ?: 0
            )
        }

        /** The same after the garbage is gone: what is left is held by somebody. */
        fun takeWithoutGarbage(): ResourceSample {
            repeat(2) {
                Runtime.getRuntime().gc()
                Runtime.getRuntime().runFinalization()
            }
            return take()
        }
    }
}
