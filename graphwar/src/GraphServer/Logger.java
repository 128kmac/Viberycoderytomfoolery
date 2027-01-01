/*
 * Decompiled with CFR 0.152.
 */
package GraphServer;

import java.io.PrintStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Logger {
    public static void install() {
        PrintStream printStream = new PrintStream(System.out, true){
            private final DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

            private String stamp() {
                return "[" + LocalDateTime.now().format(this.fmt) + "] ";
            }

            @Override
            public void println(String string) {
                super.println(this.stamp() + string);
            }

            @Override
            public void println(Object object) {
                this.println(String.valueOf(object));
            }
        };
        System.setOut(printStream);
        System.setErr(printStream);
    }
}

