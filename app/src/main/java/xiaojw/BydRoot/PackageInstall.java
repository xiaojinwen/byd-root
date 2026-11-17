package xiaojw.BydRoot;

import java.util.HashSet;
import java.util.Set;

/**
 * 安装落地判定：部分车机的 pm install 返回 Success 时包还没注册完（dexopt / data/app 拷贝仍在后台），
 * 这时立刻删临时安装包或执行后续步骤会失败（表现为「刚执行就报没装好」）。
 * 这里通过「安装前后第三方包集合的差集」判断新包是否真正注册。
 */
public final class PackageInstall {

    /** 第三方包集合；失败时返回空集合（调用方据此跳过等待，避免白等）。 */
    public static Set<String> listThirdParty(AdbClient adb, UiBridge ui) {
        Set<String> out = new HashSet<>();
        try {
            String text = adb.shell("pm list packages -3", 20000);
            if (text != null) {
                for (String line : text.split("\n")) {
                    line = line.trim();
                    if (line.startsWith("package:")) out.add(line.substring(8).trim());
                }
            }
        } catch (Exception e) {
            if (ui != null) ui.log("warn", "读取已安装应用列表失败：" + e.getMessage());
        }
        return out;
    }

    /**
     * 等待安装真正结束。返回新出现的包名；超时或无法判定（升级安装没有新包）返回 null。
     * before 为空说明列表读取失败，此时只做固定等待，不做差集判断。
     */
    public static String awaitNewPackage(AdbClient adb, UiBridge ui, Set<String> before, long timeoutMs) {
        if (before == null || before.isEmpty()) {
            sleep(3000);
            return null;
        }
        long start = System.currentTimeMillis();
        long deadline = start + timeoutMs;
        boolean announced = false;
        while (System.currentTimeMillis() < deadline) {
            if (ui != null && ui.isCancelled()) return null;
            Set<String> now = listThirdParty(adb, null);
            for (String p : now) {
                if (!before.contains(p)) return p;
            }
            if (!announced && ui != null) {
                ui.log("info", "等待车机完成安装（包管理器还没注册新应用）…");
                announced = true;
            }
            // 首次安装一般在 Success 后 1~2 秒内注册；8 秒还没有新包，按「覆盖安装」处理，不再空等。
            if (System.currentTimeMillis() - start > 8000) {
                if (ui != null && announced) ui.log("info", "未发现新包，判断为覆盖安装，继续下一步");
                return null;
            }
            sleep(1500);
        }
        return null;
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private PackageInstall() { }
}
