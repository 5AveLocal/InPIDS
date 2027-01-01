package me.fiveave.inpids;

import com.bergerkiller.bukkit.tc.properties.TrainProperties;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

import static me.fiveave.inpids.main.*;
import static me.fiveave.inpids.pidsupdate.updateMultiPlatPidsDisplay;
import static me.fiveave.inpids.pidsupdate.updateSinglePidsDisplay;
import static me.fiveave.inpids.statimelist.getTimeToStation;

/// Platform PIDS system class
class platpidssys {
    /// Station code
    final String stacode;
    /// Platform number
    final String plat;
    /// List of departure record lists
    final ArrayList<deprec> depreclist;
    /// Set of PIDS displays
    Set<String> pidsset;
    /// Stop clock
    boolean stopclock;

    /// @param stacode Station code
    /// @param plat    Platform number
    platpidssys(String stacode, String plat) {
        stopclock = false;
        depreclist = new ArrayList<>();
        pidsset = new HashSet<>();
        this.stacode = stacode;
        this.plat = plat;
        String staplat = stacode + "." + plat;
        String locpath = staplat + ".locations";
        ConfigurationSection cs = stapidslist.dataconfig.getConfigurationSection(locpath);
        if (cs != null) {
            pidsset = cs.getKeys(false);
        }
        // Start clock
        Bukkit.getScheduler().runTaskLater(plugin, this::clock, 1);
    }

    /// Platform PIDS loop clock (every tick)
    void clock() {
        // Update time
        boolean removed = depreclist.removeIf(dr -> {
            if (dr == null) return true;
            String trainname = dr.getName();
            if (!TrainProperties.exists(trainname)) {
                trainlist.dataconfig.set(trainname, null);
                tlsave = true;
                return true;
            }
            int settime = getTimeToStation(trainname, stacode);
            if (settime == Integer.MIN_VALUE || !trainlist.dataconfig.contains(trainname)) {
                return true;
            }
            dr.setTime(settime);
            return false;
        });
        if (removed) {
            sortPidsList();
        }
        // Update PIDS display
        for (String pids : pidsset) {
            updateSinglePidsDisplay(stacode, plat, depreclist, pids);
        }
        // Update multi-platform PIDS displays that include this platform
        ConfigurationSection staCs = stapidslist.dataconfig.getConfigurationSection(stacode);
        if (staCs != null) {
            for (String key : staCs.getKeys(false)) {
                if (key.contains(",") && java.util.Arrays.asList(key.split(",")).contains(plat)) {
                    ConfigurationSection locCs = staCs.getConfigurationSection(key + ".locations");
                    if (locCs != null) {
                        for (String pids : locCs.getKeys(false)) {
                            updateMultiPlatPidsDisplay(stacode, key, pids);
                        }
                    }
                }
            }
        }
        // If clock continues
        if (!stopclock) {
            Bukkit.getScheduler().runTaskLater(plugin, this::clock, 1);
        } else {
            // Remove object from pidsrecmap to allow for restart
            String staplat = stacode + "." + plat;
            pidsrecmap.remove(staplat);
        }
        // If depreclist is empty, stop clock in next tick
        if (depreclist.isEmpty()) {
            stopclock = true;
        }
    }

    /// Adds of modifies departures record
    ///
    /// @param dr deprec object
    void addOrModifyDeprec(deprec dr) {
        boolean found = false;
        for (deprec dr0 : depreclist) {
            if (dr0.getName().equals(dr.getName())) {
                dr0.setTime(dr.getTime());
                found = true;
                break;
            }
        }
        // If not found
        if (!found) {
            depreclist.add(dr);
        }
        sortPidsList();
    }

    /// Removes departure record
    ///
    /// @param dr deprec object
    void removeDeprec(deprec dr) {
        for (deprec dr0 : depreclist) {
            /* deprec object may be newly created and thus has different signatures,
            even though contents of both are the same,
            so just compare train name and arrival time is sufficient */
            if (dr0.getName().equals(dr.getName()) && dr0.getTime() == dr.getTime()) {
                depreclist.remove(dr0);
                sortPidsList();
                break;
            }
        }
    }

    /// Sorts the PIDS list based on arrival time
    void sortPidsList() {
        depreclist.sort(Comparator.comparingDouble(deprec::getTime));
    }
}
