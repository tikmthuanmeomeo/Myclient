package dev.zenoware;

import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ClientLog {
    private static final Logger LOGGER = LoggerFactory.getLogger("Horizon");
    private static final Set<String> REPORTED = new HashSet<>();

    public static void info(String tag, String msg, Object... args) { LOGGER.info("[" + tag + "] " + msg, args); }
    public static void debug(String tag, String msg, Object... args) { LOGGER.debug("[" + tag + "] " + msg, args); }
    public static void warn(String tag, String msg, Object... args) { LOGGER.warn("[" + tag + "] " + msg, args); }
    public static void error(String tag, String msg, Throwable t) { LOGGER.error("[" + tag + "] " + msg, t); }
    public static void errorOnce(String tag, String msg, Throwable t) {
        if (REPORTED.add(tag + msg)) error(tag, msg, t);
    }
    private ClientLog() { }
}
