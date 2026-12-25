package dev.local.ramreturn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.Arrays;
import java.util.HashSet;

/** Synthetic records matching the Android 10 vivo dump format. */
public final class RecentParserTest {
    private static final String RECENT =
            "ACTIVITY MANAGER RECENT TASKS (dumpsys activity recents)\n"
                    + "mRecentsUid=10001\nmFreezeTaskListReorderingPendingTimeout=false\n";
    private static final String RAW =
            "  Recent tasks:\n"
                + "  * Recent #0: TaskRecord{111 #1 A=org.launcher U=0 StackId=0 sz=1}\n"
                + "    intent={act=android.intent.action.MAIN cat=[android.intent.category.HOME]"
                + " flg=0x10a00100 cmp=org.launcher/.Home}\n"
                + "    hasBeenVisible=true mResizeMode=RESIZE_MODE_RESIZEABLE lastActiveTime=223"
                + " (inactive for 4s)\n";
    private static final String VISIBLE = "  Visible recent tasks (most recent first):\n";
    private static final String PREFIX = RECENT + RAW + VISIBLE;
    private static final String STANDARD =
            RAW.replace(".HOME]", ".LAUNCHER]").replace("0x10a00100", "0x10000000");
    private static final String DETACHED = STANDARD.replace("StackId=0 sz=1", "StackId=-1 sz=0");
    private static final String SECOND_DETACHED =
            DETACHED.substring(DETACHED.indexOf("  * Recent")).replace("Recent #0", "Recent #1");
    private static final String NORMAL = task(0, "org.normal");
    private static final String ACTIVITIES =
            "ACTIVITY MANAGER ACTIVITIES (dumpsys activity activities)\n";
    private static final String RESUMED =
            "    mResumedActivity: ActivityRecord{b3067f u0 org.call/.Video t417}\n";
    private static final String END =
            "  LockTaskController:\n    mLockTaskPackages (userId:packages)=\n      u0:[]\n";

    private static String task(int index, String pkg) {
        return "  * RecentTaskInfo #"
                + index
                + ": \n"
                + "    id="
                + (400 + index)
                + " stackId=124 userId=0 hasTask=true lastActiveTime=67427075\n"
                + "    baseIntent=Intent { act=android.intent.action.MAIN"
                + " cat=[android.intent.category.LAUNCHER] flg=0x30200000 cmp="
                + pkg
                + "/.Main }\n"
                + "    isExcluded=false activityType=standard windowingMode=standard"
                + " supportsSplitScreenMultiWindow=true\n"
                + "    taskDescription { colorBackground=#fffafafa colorPrimary=#ffffffff"
                + " iconRes=false iconBitmap=false }\n";
    }

    private static BufferedReader reader(String dump) {
        return new BufferedReader(new StringReader(dump));
    }

    private static void assertRecent(String dump, String... expected) throws IOException {
        assertEquals(new HashSet<>(Arrays.asList(expected)), RecentParser.recent(reader(dump)));
    }

    private static void assertForeground(String dump, String... expected) throws IOException {
        assertEquals(new HashSet<>(Arrays.asList(expected)), RecentParser.foreground(reader(dump)));
    }

    private static void rejectRecent(String dump) throws IOException {
        try {
            RecentParser.recent(reader(dump));
            fail("Accepted an invalid recent-task dump: " + dump);
        } catch (RecentParser.Invalid expected) {
            // An invalid sample must be distinguishable from an empty task list.
        }
    }

    private static void rejectForeground(String dump) throws IOException {
        try {
            RecentParser.foreground(reader(dump));
            fail("Accepted an invalid activity dump: " + dump);
        } catch (RecentParser.Invalid expected) {
            // Only a parser rejection counts as success. I/O failures propagate.
        }
    }

    @Test
    public void recentAcceptsUnixAndWindowsLineEndings() throws IOException {
        assertRecent(PREFIX + NORMAL, "org.normal");
        assertRecent((PREFIX + NORMAL).replace("\n", "\r\n"), "org.normal");
    }

    @Test
    public void visibleCardsDeduplicatePackagesAndKeepOffscreenTasks() throws IOException {
        assertRecent(
                PREFIX
                        + NORMAL
                        + task(1, "org.normal")
                        + task(2, "org.offscreen").replace("hasTask=true", "hasTask=false"),
                "org.normal",
                "org.offscreen");
        assertRecent(
                RECENT
                        + DETACHED
                        + VISIBLE
                        + NORMAL.replace("stackId=124", "stackId=-1")
                                .replace("hasTask=true", "hasTask=false"),
                "org.normal");
    }

    @Test
    public void recentSkipsExcludedOtherProfileAndSystemTasks() throws IOException {
        assertRecent(
                PREFIX
                        + NORMAL
                        + task(1, "org.excluded").replace("isExcluded=false", "isExcluded=true")
                        + task(2, "org.profile").replace("userId=0", "userId=10")
                        + task(3, "org.launcher")
                                .replace("activityType=standard", "activityType=home")
                        + task(4, "org.overview")
                                .replace("activityType=standard", "activityType=recents"),
                "org.normal");
    }

    @Test
    public void emptyListsAndNonCardRawRecordsAreRecognized() throws IOException {
        assertRecent(RECENT);
        assertRecent(RECENT + RAW);
        assertRecent(RECENT + VISIBLE);
        assertRecent(
                RECENT + RAW.replace(".HOME]", ".LAUNCHER]").replace("0x10a00100", "0x00800000"));
        assertRecent(
                RECENT
                        + STANDARD.replace(
                                "    intent=",
                                "    autoRemoveRecents=false activityType=home\n    intent="));
        assertRecent(
                RECENT + STANDARD.replace("    intent=", "    activityType=recents\n    intent="));
    }

    @Test
    public void completeDetachedRecordsAreNotCardsWhenVisibleSectionIsAbsent() throws IOException {
        assertRecent(RECENT + DETACHED);
        assertRecent(RECENT + DETACHED.replace("StackId=-1", "stackId=-1"));
        assertRecent(RECENT + RAW + SECOND_DETACHED);
    }

    @Test
    public void ambiguousRawRecordsMustNotCountAsAnEmptyList() throws IOException {
        rejectRecent(RECENT + DETACHED.replace("sz=0", "sz=1"));
        rejectRecent(RECENT + DETACHED.replace("StackId=-1", "StackId=3"));
        rejectRecent(RECENT + DETACHED.substring(0, DETACHED.indexOf("hasBeenVisible")));
        rejectRecent(RECENT + STANDARD + SECOND_DETACHED);
        rejectRecent(RECENT + STANDARD);
        rejectRecent(RECENT + RAW.substring(0, RAW.indexOf("hasBeenVisible")));
    }

    @Test
    public void missingAndUnknownSectionsAreRejected() throws IOException {
        rejectRecent("");
        rejectRecent(RECENT + "unrecognized data\n");
        rejectRecent(RECENT + "  Recent tasks:\n");
        rejectRecent(PREFIX + NORMAL + "  * unknown task\n");
    }

    @Test
    public void visibleTaskNumbersMustBeContiguousAndUnique() throws IOException {
        rejectRecent(PREFIX + task(1, "org.skipped"));
        rejectRecent(PREFIX + NORMAL + NORMAL);
    }

    @Test
    public void partialAndMalformedVisibleTaskRecordsAreRejected() throws IOException {
        rejectRecent(PREFIX + NORMAL.substring(0, NORMAL.indexOf("taskDescription")));
        rejectRecent(PREFIX + NORMAL.replace("cmp=", "unresolved="));
        rejectRecent(PREFIX + NORMAL.replace("userId=0", "unknownUser=true"));
        rejectRecent(PREFIX + NORMAL.replace("isExcluded=false", "isExcluded=unknown"));
    }

    @Test
    public void permissionDenialAndTimeoutInvalidateCompleteLookingTasks() throws IOException {
        rejectRecent(PREFIX + NORMAL + "Permission Denial: not allowed to dump\n");
        rejectRecent(PREFIX + NORMAL + "*** SERVICE DUMP TIMEOUT EXPIRED ***\n");
    }

    @Test
    public void foregroundIncludesSplitScreenAndFocusedAppsAndIgnoresPausedApps()
            throws IOException {
        assertForeground(ACTIVITIES + RESUMED + END, "org.call");
        assertForeground(
                ACTIVITIES
                        + RESUMED
                        + " ResumedActivity:ActivityRecord{b3067f u0 org.call/.Video t417}\n"
                        + " mResumedActivity: ActivityRecord{ffd u0 org.split/.Visible t410}\n"
                        + " mFocusedApp=AppWindowToken{34 token=Token{ActivityRecord{abc u0"
                        + " org.photo/.Viewer t23}}}\n"
                        + " mLastPausedActivity: ActivityRecord{cba u0 org.old/.Other t22}\n"
                        + END,
                "org.call",
                "org.split",
                "org.photo");
    }

    @Test
    public void foregroundRejectsMissingUntrustedOrInvalidRecords() throws IOException {
        rejectForeground(ACTIVITIES + RESUMED);
        rejectForeground(ACTIVITIES + "mResumedActivity: null\n" + END);
        rejectForeground(ACTIVITIES + RESUMED.replace("u0 ", "u10 ") + END);
        rejectForeground(ACTIVITIES + RESUMED + "mResumedActivity: ???\n" + END);
        rejectForeground(ACTIVITIES + RESUMED + END + "Permission denied\n");
    }
}
