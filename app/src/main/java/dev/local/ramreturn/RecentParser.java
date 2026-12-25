package dev.local.ramreturn;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Android 10 vivo text format. Never infer a removal from an incomplete record. */
final class RecentParser {
    private RecentParser() {}

    private static final String PKG = "[a-zA-Z_][a-zA-Z0-9_]*(?:\\.[a-zA-Z_][a-zA-Z0-9_]*)*";
    private static final Pattern COMPONENT = Pattern.compile("(?:^|\\s)cmp=(" + PKG + ")/[^\\s}]+");
    private static final Pattern INDEX = Pattern.compile("\\* RecentTaskInfo #([0-9]+):");
    private static final Pattern USER = Pattern.compile("(?:^|\\s)userId=(\\d+)(?:\\s|$)");
    private static final Pattern RAW =
            Pattern.compile("\\* Recent #(\\d+): TaskRecord\\{.* U=(\\d+) .*\\}");
    private static final Pattern FLAGS =
            Pattern.compile("(?:^|\\s)flg=0x([0-9a-fA-F]{1,8})(?:\\s|\\})");
    private static final Pattern SYSTEM_TYPE =
            Pattern.compile("(?:^|\\s)activityType=(?:home|recents)(?:\\s|\\}|$)");
    private static final Pattern NO_STACK = Pattern.compile("(?:^|\\s)[Ss]tackId=-1(?:\\s|\\}|$)");
    private static final Pattern NO_ACTIVITIES = Pattern.compile("\\ssz=0(?:\\s|\\})");
    private static final Pattern TYPE =
            Pattern.compile("^isExcluded=(true|false) activityType=([^ ]+)(?: |$)");
    private static final Pattern RESUMED =
            Pattern.compile(
                    "^(?:mResumedActivity|ResumedActivity|topResumedActivity|mFocusedActivity|mFocusedApp)\\s*[:=]\\s*(.*)$");
    private static final Pattern RECORD =
            Pattern.compile("ActivityRecord\\{[^ ]+ u(\\d+) (" + PKG + ")/[^\\s}]+(?: |\\})");

    static final class Invalid extends IOException {
        private static final long serialVersionUID = 1L;

        Invalid(String message) {
            super(message);
        }
    }

    private static String line(BufferedReader in) throws IOException {
        String s = in.readLine();
        if (s == null) return null;
        if (s.length() > 65536) throw new Invalid("系统输出过长");
        s = s.trim();
        if (s.contains("Permission Denial")
                || s.contains("Permission denied")
                || s.contains("SecurityException")
                || s.contains("not allowed to dump")) {
            if (s.contains("PACKAGE_USAGE_STATS")) throw new Invalid("缺少 PACKAGE_USAGE_STATS 权限");
            if (s.contains("get_usage_stats")) throw new Invalid("未允许使用情况访问");
            if (s.contains("android.permission.DUMP")) throw new Invalid("系统拒绝 DUMP 权限");
            throw new Invalid("系统拒绝读取任务");
        }
        if (s.contains("DUMP TIMEOUT")
                || s.contains("DUMP FAILED")
                || s.contains("DUMP TIMED OUT")
                || s.startsWith("Exception occurred")
                || s.startsWith("Can't find service")
                || s.startsWith("Failure while dumping")
                || s.startsWith("Error dumping")) throw new Invalid("系统任务读取失败");
        return s;
    }

    private static Invalid bad() {
        return new Invalid("最近任务格式不完整");
    }

    // Android 10 omits the whole visible section when no cards remain. Accept that case
    // only if there are no raw tasks, or every complete raw task is plainly not a card.
    private static final class RawList {
        int count;
        boolean emptyMarker, rawHeader, ended, nonCard, detached, noActivities, uncertain;

        boolean completeNonCard() {
            // This fallback applies only when the visible section is entirely absent.
            // A visible entry still counts even if it currently has no live process.
            return ended && (nonCard || (detached && noActivities));
        }

        void add(String s) {
            emptyMarker =
                    s.equals("mFreezeTaskListReorderingPendingTimeout=false")
                            || s.equals("mFreezeTaskListReorderingPendingTimeout=true");
            if (s.equals("Recent tasks:")) rawHeader = true;
            if (s.startsWith("* Recent #")) {
                if (count > 0 && !completeNonCard()) uncertain = true;
                Matcher m = RAW.matcher(s);
                if (!m.matches() || !Integer.toString(count).equals(m.group(1))) {
                    uncertain = true;
                    return;
                }
                count++;
                ended = false;
                nonCard = !"0".equals(m.group(2));
                detached = NO_STACK.matcher(s).find();
                noActivities = NO_ACTIVITIES.matcher(s).find();
                if (SYSTEM_TYPE.matcher(s).find()) nonCard = true;
            } else if (ended) {
                uncertain = true;
            } else if (s.startsWith("intent={")) {
                Matcher f = FLAGS.matcher(s);
                if (s.contains("cat=[android.intent.category.HOME]")
                        || (f.find() && (Long.parseLong(f.group(1), 16) & 0x00800000L) != 0))
                    nonCard = true;
            } else if (s.startsWith("stackId=") || s.startsWith("StackId=")) {
                detached = NO_STACK.matcher(s).find();
            } else if (s.startsWith("autoRemoveRecents=") || s.startsWith("activityType=")) {
                if (SYSTEM_TYPE.matcher(s).find()) nonCard = true;
            } else if (s.startsWith("hasBeenVisible=")
                    && s.contains(" lastActiveTime=")
                    && s.endsWith("s)")) ended = true;
        }

        boolean empty() {
            return !uncertain && (count == 0 ? emptyMarker && !rawHeader : completeNonCard());
        }
    }

    private static final class Task {
        boolean user, owner, base, flags, show, description;
        String pkg;

        void add(String s) throws IOException {
            if (s.startsWith("id=")) {
                Matcher m = USER.matcher(s);
                if (user || !m.find()) throw bad();
                user = true;
                owner = "0".equals(m.group(1));
            } else if (s.startsWith("baseIntent=")) {
                if (base || !user || !s.startsWith("baseIntent=Intent {") || !s.endsWith("}"))
                    throw bad();
                base = true;
                Matcher m = COMPONENT.matcher(s);
                if (m.find()) {
                    pkg = m.group(1);
                    if (m.find()) throw bad();
                }
            } else if (s.startsWith("isExcluded=")) {
                Matcher m = TYPE.matcher(s);
                if (flags || !base || !m.find()) throw bad();
                flags = true;
                String type = m.group(2);
                show =
                        owner
                                && "false".equals(m.group(1))
                                && !"home".equals(type)
                                && !"recents".equals(type);
            } else if (s.startsWith("taskDescription ")) {
                if (description || !flags || !s.endsWith("}")) throw bad();
                description = true;
            } else throw bad();
        }

        void finish(Set<String> out) throws IOException {
            if (!user || !base || !flags || !description || (show && pkg == null)) throw bad();
            if (show) out.add(pkg);
        }
    }

    static Set<String> recent(BufferedReader in) throws IOException {
        Set<String> result = new HashSet<>();
        boolean header = false, visible = false;
        RawList raw = new RawList();
        int count = 0;
        Task task = null;
        for (String s; (s = line(in)) != null; ) {
            if (s.isEmpty()) continue;
            if (s.startsWith("ACTIVITY MANAGER RECENT TASKS")) {
                if (header) throw bad();
                header = true;
                continue;
            }
            if (!header) throw bad();
            if (s.equals("Visible recent tasks (most recent first):")) {
                if (visible) throw bad();
                visible = true;
                continue;
            }
            if (s.startsWith("* RecentTaskInfo")) {
                Matcher m = INDEX.matcher(s);
                if (!visible || !m.matches() || !Integer.toString(count++).equals(m.group(1)))
                    throw bad();
                if (task != null) task.finish(result);
                task = new Task();
                continue;
            }
            if (visible) {
                if (task == null || s.startsWith("*")) throw bad();
                task.add(s);
            } else raw.add(s);
        }
        if (!header || (!visible && !raw.empty())) throw bad();
        if (task != null) task.finish(result);
        return result;
    }

    static Set<String> foreground(BufferedReader in) throws IOException {
        Set<String> result = new HashSet<>();
        boolean header = false, resumed = false, tail = false;
        for (String s; (s = line(in)) != null; ) {
            if (s.startsWith("ACTIVITY MANAGER ACTIVITIES")) {
                header = true;
                continue;
            }
            if (s.startsWith("mLockTaskPackages (userId:packages)=")) tail = true;
            Matcher m = RESUMED.matcher(s);
            if (!m.matches() || "null".equals(m.group(1))) continue;
            Matcher activity = RECORD.matcher(m.group(1));
            if (!header || !activity.find() || !"0".equals(activity.group(1)))
                throw new Invalid("无法确认当前用户和前台");
            result.add(activity.group(2));
            if (s.contains("ResumedActivity")) resumed = true;
        }
        if (!header || !resumed || !tail || result.isEmpty()) throw new Invalid("无法确认前台应用");
        return result;
    }
}
