package me.fiveave.inpids;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import static me.fiveave.inpids.main.*;

/// Station time list class
class statimelist {
    /// File object
    private final File file;
    /// List of station codes
    private final ArrayList<String> stacode;
    /// Map of station code to index for O(1) lookup
    private final Map<String, Integer> staindexmap;
    /// List of station names
    private final ArrayList<String[]> staname;
    /// List of platforms
    private final ArrayList<String> plat;
    /// List of arrival times
    private final ArrayList<Integer> time;
    /// List of booleans on whether train will stop at station
    private final ArrayList<Boolean> stop;
    /// List of transfer lines
    private final ArrayList<String> transfers;
    /// List of door opening directions
    private final ArrayList<String> doordir;
    /// Number of stations
    private int size;

    /// Station time list object
    ///
    /// @param linesys Line system (line, train type, destination, etc.)
    statimelist(String linesys) {
        file = new File(plugin.getDataFolder() + "/statimelist/" + linesys + ".csv");
        stacode = new ArrayList<>();
        staindexmap = new HashMap<>();
        staname = new ArrayList<>();
        plat = new ArrayList<>();
        time = new ArrayList<>();
        stop = new ArrayList<>();
        transfers = new ArrayList<>();
        doordir = new ArrayList<>();
        readFile();
    }

    /// Gets time needed to go to target station
    ///
    /// @param trainname Train name
    /// @param targetsta Target station
    /// @return Time to target station
    static int getTimeToStation(String trainname, String targetsta) {
        String linesys = trainlist.dataconfig.getString(trainname + ".linesys");
        String location = trainlist.dataconfig.getString(trainname + ".location");
        int time = trainlist.dataconfig.getInt(trainname + ".time");
        // Integer.MIN_VALUE meaning train is null, or has already passed station
        if (linesys == null) {
            return Integer.MIN_VALUE;
        }
        statimelist stl = stlmap.get(linesys);
        if (stl == null) {
            return Integer.MIN_VALUE;
        }
        int currentstaindex = stl.getStaIndex(location);
        int targetstaindex = stl.getStaIndex(targetsta);
        // Early return for unknown stations or targets that are previous stations
        if (currentstaindex == -1 || targetstaindex == -1 || targetstaindex < currentstaindex) {
            return Integer.MIN_VALUE;
        }
        int totaltime = 0;
        for (int i = currentstaindex; i <= targetstaindex; i++) {
            totaltime += i == currentstaindex ? time : stl.getTime().get(i);
        }
        return totaltime;
    }

    ArrayList<Integer> getTime() {
        return time;
    }

    ArrayList<String> getPlat() {
        return plat;
    }

    ArrayList<String[]> getStaname() {
        return staname;
    }

    ArrayList<String> getStacode() {
        return stacode;
    }

    /// Reads .csv file in statimelist folder
    private void readFile() {
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            int index = 0;
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] linesplit = line.split(",");
                int namesize = linesplit.length - 6;

                String thiscode = linesplit[0];
                String[] thisstaname = new String[namesize];
                System.arraycopy(linesplit, 1, thisstaname, 0, namesize);
                String thisplat = linesplit[namesize + 1];
                int thistime = Integer.parseInt(linesplit[namesize + 2]);
                boolean thisstop = linesplit[namesize + 3].equals("stop");
                String thisdoordir = linesplit[namesize + 4];
                String thistransfers = linesplit[namesize + 5];

                stacode.add(thiscode);
                staindexmap.putIfAbsent(thiscode, index);
                staname.add(thisstaname);
                plat.add(thisplat);
                time.add(thistime);
                stop.add(thisstop);
                doordir.add(thisdoordir);
                transfers.add(thistransfers);

                index++;
            }
            size = index;
        } catch (IOException e) {
            errorLog(new Exception("Could not read statimelist file " + file.getName()));
        }
    }

    /// Gets the station index for a station code in O(1) time
    ///
    /// @param sta Station code
    /// @return Station index, or -1 if not found
    int getStaIndex(String sta) {
        if (sta == null) {
            return -1;
        }
        return staindexmap.getOrDefault(sta, -1);
    }

    ArrayList<Boolean> getStop() {
        return stop;
    }

    int getSize() {
        return size;
    }

    ArrayList<String> getTransfers() {
        return transfers;
    }

    ArrayList<String> getDoorDir() {
        return doordir;
    }
}
