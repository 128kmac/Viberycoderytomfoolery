/*
 * Decompiled with CFR 0.152.
 */
package GraphServer;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class Banlist {
    private final String filePath;
    private volatile Set<String> bannedNames = Collections.emptySet();
    private volatile Set<String> bannedIps = Collections.emptySet();

    public Banlist(String string) {
        this.filePath = string;
        try {
            new File(string).createNewFile();
        }
        catch (IOException iOException) {
            iOException.printStackTrace();
        }
        this.reload();
    }

    public synchronized Set<String> reload() {
        Set<String> oldNames = this.bannedNames;
        Set<String> oldIps = this.bannedIps;
        Set<String> names = new HashSet<String>();
        Set<String> ips = new HashSet<String>();
        try {
            BufferedReader reader = new BufferedReader(new FileReader(this.filePath));
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    if (line.matches("\\d+\\.\\d+\\.\\d+\\.\\d+") || line.contains(":")) {
                        ips.add(line);
                        continue;
                    }
                    names.add(line.toLowerCase());
                }
            }
            finally {
                reader.close();
            }
        }
        catch (IOException iOException) {
            // empty catch block
        }
        this.bannedNames = names;
        this.bannedIps = ips;
        Set<String> added = new HashSet<String>(names);
        added.addAll(ips);
        added.removeAll(oldNames);
        added.removeAll(oldIps);
        return added;
    }

    public boolean isBanned(String string, String string2) {
        return this.bannedIps.contains(string2) || string != null && this.bannedNames.contains(string.toLowerCase());
    }
}

