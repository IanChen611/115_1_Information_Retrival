package ir.fusionir.experiment;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** 量測目前程序（含 native runtime）的尖峰實體記憶體使用量。 */
public final class ProcessMemoryProbe {

    private ProcessMemoryProbe() {
    }

    public record ProbeResult(long peakBytes, String method) {
    }

    public static ProbeResult samplePeakMemory() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        long pid = ProcessHandle.current().pid();

        if (os.contains("win")) {
            long peak = sampleWindowsPeakWorkingSet(pid);
            if (peak > 0) {
                return new ProbeResult(peak, "windows-PeakWorkingSet64");
            }
        } else if (os.contains("linux")) {
            long peak = sampleLinuxVmHwm();
            if (peak > 0) {
                return new ProbeResult(peak, "linux-proc-VmHWM");
            }
        }

        MemoryMXBean bean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = bean.getHeapMemoryUsage();
        MemoryUsage nonHeap = bean.getNonHeapMemoryUsage();
        long committed = Math.max(0L, heap.getCommitted()) + Math.max(0L, nonHeap.getCommitted());
        long used = Math.max(0L, heap.getUsed()) + Math.max(0L, nonHeap.getUsed());
        return new ProbeResult(Math.max(committed, used), "jvm-memory-mxbean-fallback");
    }

    private static long sampleWindowsPeakWorkingSet(long pid) {
        Process process = null;
        try {
            process = new ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-NonInteractive",
                    "-Command",
                    "(Get-Process -Id " + pid + ").PeakWorkingSet64")
                    .redirectErrorStream(true)
                    .start();
            String output;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                output = reader.readLine();
            }
            if (!process.waitFor(5, TimeUnit.SECONDS) || process.exitValue() != 0 || output == null) {
                return -1L;
            }
            return Long.parseLong(output.strip());
        } catch (IOException | NumberFormatException e) {
            return -1L;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return -1L;
        } finally {
            if (process != null) {
                process.destroyForcibly();
            }
        }
    }

    private static long sampleLinuxVmHwm() {
        Path status = Path.of("/proc/self/status");
        if (!Files.isRegularFile(status)) {
            return -1L;
        }
        try {
            for (String line : Files.readAllLines(status, StandardCharsets.UTF_8)) {
                if (line.startsWith("VmHWM:")) {
                    String num = line.replaceAll("[^0-9]", "");
                    if (!num.isEmpty()) {
                        return Long.parseLong(num) * 1024L;
                    }
                }
            }
        } catch (IOException | NumberFormatException ignored) {
            return -1L;
        }
        return -1L;
    }
}
