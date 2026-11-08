package org.aliveclean;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

/** Reports whether the LSPosed module and root access are actually usable. */
final class ModuleStatus {
    static boolean rootActive() {
        return run("su", "-c", "id").contains("uid=0");
    }

    /** LSPosed writes one module log per boot; the newest one must mention us. */
    static boolean lspActive() {
        String newest = run("su", "-c",
                "ls -t /data/adb/lspd/log/modules_*.log 2>/dev/null | head -1").trim();
        if (newest.isEmpty()) return false;
        return exitCode("su", "-c", "grep -q org.aliveclean '" +
                newest.replace("'", "'\"'\"'") + "' 2>/dev/null") == 0;
    }

    private static int exitCode(String... command) {
        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            // Drain output so the child never blocks on a full pipe.
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), "UTF-8"))) {
                while (in.readLine() != null) { /* discard */ }
            }
            if (!process.waitFor(6, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return -1;
            }
            return process.exitValue();
        } catch (Exception unavailable) {
            return -1;
        } finally {
            if (process != null) process.destroy();
        }
    }

    private static String run(String... command) {
        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), "UTF-8"))) {
                for (String line; (line = in.readLine()) != null; ) {
                    if (output.length() < 8192) output.append(line).append('\n');
                }
            }
            if (!process.waitFor(6, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return "";
            }
            return output.toString();
        } catch (Exception unavailable) {
            return "";
        } finally {
            if (process != null) process.destroy();
        }
    }

    private ModuleStatus() {}
}
