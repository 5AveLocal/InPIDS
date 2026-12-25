package me.fiveave.inpids;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.events.SignActionEvent;
import com.bergerkiller.bukkit.tc.events.SignChangeActionEvent;
import com.bergerkiller.bukkit.tc.properties.TrainProperties;
import com.bergerkiller.bukkit.tc.signactions.SignAction;
import com.bergerkiller.bukkit.tc.signactions.SignActionType;
import com.bergerkiller.bukkit.tc.utils.SignBuildOptions;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.checkerframework.checker.nullness.qual.NonNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Objects;
import java.util.Set;

import static me.fiveave.inpids.cmds.findPids;
import static me.fiveave.inpids.main.*;
import static me.fiveave.inpids.pidsupdate.getPidsLocFromPosPath;
import static me.fiveave.inpids.pidsupdate.getPospath;
import static me.fiveave.inpids.statimelist.getTimeToStation;

/// inpidsupdate sign class
class updatesign extends SignAction {

    private static void arrivalTextPa(String stat, statimelist stl, String linesys, String location) {
        if (stat != null && stat.equals("arrive")) {
            // Initial setup
            int thisstaindex = stl.getStaIndex(location);
            String stacode = stl.getStacode().get(thisstaindex);
            String staplat = stacode + "." + stl.getPlat().get(thisstaindex);
            String locpath = staplat + ".locations";
            ConfigurationSection cs = stapidslist.dataconfig.getConfigurationSection(locpath);
            Set<String> pidsset;
            if (cs != null) {
                // Get reference points for playing text PA
                pidsset = cs.getKeys(false);
                ArrayList<Location> refloclist = new ArrayList<>();
                for (String pidsindex : pidsset) {
                    String pospath = getPospath(pidsindex, staplat);
                    ArrayList<Location> loclist = getPidsLocFromPosPath(pospath);
                    refloclist.add(loclist.get(0));
                }
                // Cache arrival PAs for this run
                HashMap<Location, String> arrivalpalist = new HashMap<>();
                // For every player find the most suitable PIDS
                for (Player p : Bukkit.getOnlinePlayers()) {
                    // Find min distance of ref point to player
                    double mindist = Double.MAX_VALUE;
                    Location mindistloc = null;
                    stylerec mindistsr = null;
                    cmds.FindPidsResult mindistfpr = null;
                    for (Location refpt : refloclist) {
                        if (refpt.getWorld() != p.getWorld()) continue;
                        double dist = p.getLocation().distance(refpt);
                        // Skip to next if not shorter
                        if (dist >= mindist) continue;
                        // Get style for this PIDS display
                        cmds.FindPidsResult fpr = findPids(p.getWorld().getBlockAt(refpt));
                        if (fpr != null) {
                            // staplat is already known, only PIDS no. is needed
                            String stylepath = staplat + ".locations." + fpr.pidsno() + ".style";
                            String pidsstyle = stapidslist.dataconfig.getString(stylepath);
                            stylerec sr = stylemap.get(pidsstyle);
                            int paradius = sr.getPaRadius();
                            // Must be in range as well
                            if (dist <= paradius) {
                                mindist = dist;
                                mindistloc = refpt;
                                mindistsr = sr;
                                mindistfpr = fpr;
                            }
                        }
                    }
                    // Play PA to player (if found)
                    if (mindistloc != null) {
                        // If found in cache
                        if (arrivalpalist.containsKey(mindistloc)) {
                            String s = arrivalpalist.get(mindistloc);
                            p.sendMessage(s);
                        } else {
                            int terminusindex = stl.getSize() - 1;
                            boolean atterminus = stl.getStacode().get(terminusindex).equals(stacode);
                            String arrivepa = atterminus ? mindistsr.getTextPa().get("notinservice") : mindistsr.getTextPa().get("arrive");
                            if (arrivepa != null) {
                                StringBuilder strb = getArrivePaPlaceholderReplacedString(stl, linesys, mindistfpr.sta(), arrivepa);
                                String str = strb.toString();
                                // Put converted string in cache
                                arrivalpalist.put(mindistloc, str);
                                p.sendMessage(str);
                            }
                        }
                    }
                }
            }
        }
    }

    static @NonNull StringBuilder getArrivePaPlaceholderReplacedString(statimelist stl, String linesys, String location, String str) {
        int thisstaindex = stl.getStaIndex(location);
        String[] line = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".line")).split("\\|");
        String linecolor = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".line_color"));
        String[] type = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".type")).split("\\|");
        String typecolor = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".type_color"));
        String orilinecode = linetypelist.dataconfig.getString(linesys + ".ori_line_code");
        String altlinecode = linetypelist.dataconfig.getString(linesys + ".alt_line_code");
        StringBuilder strb = new StringBuilder();
        ArrayList<String[]> staname = stl.getStaname();
        ArrayList<String> stacode = stl.getStacode();
        ArrayList<String> transfers = stl.getTransfers();
        int stlsize = stl.getSize();
        int terminusindex = stlsize - 1;
        String[] dest = staname.get(terminusindex);
        // Station counter
        int i = 0;
        for (int selindex = i - thisstaindex; selindex < stlsize - thisstaindex; selindex++) {
            if (str.contains("%sta_" + selindex)) {
                i = selindex + thisstaindex;
                break;
            }
        }
        int selindex = i - thisstaindex;
        String appendedstr = str;
        boolean append = true;
        // Lines and train types
        // Replacement of specific languages
        for (int langcount = 0; langcount < dest.length; langcount++) {
            appendedstr = appendedstr.replace("%dest_" + langcount, dest[langcount]);
        }
        for (int langcount = 0; langcount < line.length; langcount++) {
            appendedstr = appendedstr.replace("%line_" + langcount, line[langcount]);
        }
        for (int langcount = 0; langcount < type.length; langcount++) {
            appendedstr = appendedstr.replace("%type_" + langcount, type[langcount]);
        }
        // General replacements
        appendedstr = appendedstr
                .replace("%dest", String.join(" ", dest))
                .replace("%line_color", linecolor)
                .replace("%type_color", typecolor)
                .replace("%line", String.join(" ", line))
                .replace("%type", String.join(" ", type));

        // Station display
        if (i >= stlsize && (str.contains("%sta_") || str.contains("%trans_") || str.contains("%line_color"))) {
            append = false;
        } else if (i < stlsize) {
            // Replacement of specific languages (format: %<param>_<index>_<lang>)
            for (int langcount = 0; langcount < staname.get(i).length; langcount++) {
                appendedstr = appendedstr.replace("%sta_" + selindex + "_" + langcount, staname.get(i)[langcount]);
            }
            // General replacements
            String thisstacode = stacode.get(i);
            if (orilinecode != null && altlinecode != null) {
                thisstacode = thisstacode.replace(orilinecode, altlinecode);
            }
            appendedstr = appendedstr
                    .replace("%sta_code_" + selindex, thisstacode)
                    .replace("%sta_" + selindex, String.join(" ", staname.get(i)))
                    .replace("%trans_" + selindex, String.join(" ", transfers.get(i)));
        }
        // Color replacement
        appendedstr = colorparser.parseColors(appendedstr);
        // Appending and station counting
        if (append) {
            strb.append(appendedstr);
            strb.append("\n");
        }
        return strb;
    }

    @Override
    public boolean match(SignActionEvent info) {
        return info.isType("inpidsupdate");
    }

    @Override
    public void execute(SignActionEvent cartevent) {
        if (cartevent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON) && cartevent.hasRailedMember() && cartevent.isPowered()) {
            // Train info
            MinecartGroup mg = cartevent.getGroup();
            String trainname = mg.getProperties().getTrainName();
            // Get sign info
            String linesys = cartevent.getLine(2); // linesys includes both line name and train type
            statimelist stl = stlmap.get(linesys);
            if (stl == null) {
                errorLog(new Exception(linesys + ".csv does not exist!"));
                return;
            }
            String[] l3 = cartevent.getLine(3).split(" ");
            String location = l3[0]; // Location: station on linesys
            String oldlocation = trainlist.dataconfig.getString(trainname + ".location");
            String oldlinesys = trainlist.dataconfig.getString(trainname + ".linesys");
            String stat = null; // Train status: drive / arr / stop
            boolean samelinesys = oldlinesys == null || linesys.equals(oldlinesys);
            // If location or linesys is different then stat is "drive" by default
            if (oldlocation != null && !oldlocation.equals(location) || !samelinesys) {
                stat = "drive";
            }
            // For old line (if different)
            if (!samelinesys) {
                statimelist oldstl = stlmap.get(oldlinesys);
                for (int i = 0; i < oldstl.getSize(); i++) {
                    String stacode = oldstl.getStacode().get(i);
                    String plat = oldstl.getPlat().get(i);
                    String staplat = stacode + "." + plat;
                    // Prepare info for platpidssys
                    int statime = getTimeToStation(trainname, stacode);
                    deprec dr = new deprec(trainname, statime);
                    // Get platpidssys
                    platpidssys pps = pidsrecmap.get(staplat);
                    // Delete all
                    if (pps != null) {
                        pps.removeDeprec(dr);
                        pidsrecmap.put(staplat, pps);
                    }
                }
            }
            int time; // Time left in seconds
            if (l3.length > 1) {
                try {
                    time = Integer.parseInt(l3[1]);
                } catch (Exception e) {
                    // If stat is set instead
                    stat = l3[1];
                    // Set time to 0 only if it does not exist, or stat is "stop"
                    time = !trainlist.dataconfig.contains(trainname + ".time") || stat.equals("stop") ? 0 : trainlist.dataconfig.getInt(trainname + ".time");
                    // Arrival text PA
                    arrivalTextPa(stat, stl, linesys, location);
                }
            } else {
                time = stl.getTime().get(stl.getStaIndex(location));
            }
            // Update trainlist
            trainlist.dataconfig.set(trainname + ".linesys", linesys);
            trainlist.dataconfig.set(trainname + ".location", location);
            trainlist.dataconfig.set(trainname + ".time", time);
            // If stat is set
            if (stat != null) {
                trainlist.dataconfig.set(trainname + ".stat", stat);
            }
            trainlist.save();
            // For line
            for (int i = 0; i < stl.getSize(); i++) {
                String stacode = stl.getStacode().get(i);
                String plat = stl.getPlat().get(i);
                String staplat = stacode + "." + plat;
                // Prepare info for platpidssys
                int statime = getTimeToStation(trainname, stacode);
                deprec dr = new deprec(trainname, statime);
                // Get if exists, if not then see if train has passed station or not
                if (pidsrecmap.containsKey(staplat)) {
                    platpidssys pps = pidsrecmap.get(staplat);
                    // Delete, or add or modify?
                    if (statime == Integer.MIN_VALUE) {
                        // Delete if passed station or train is null
                        pps.removeDeprec(dr);
                    } else {
                        // Add or modify if exists and will arrive
                        pps.addOrModifyDeprec(dr);
                    }
                    pidsrecmap.put(staplat, pps);
                } else if (statime != Integer.MIN_VALUE) {
                    platpidssys pps = new platpidssys(stacode, plat);
                    pps.addOrModifyDeprec(dr);
                    pidsrecmap.put(staplat, pps);
                }
            }
            // Start trainlist clock loop (if not yet started)
            if (!tlClock) {
                trainlistClockLoop();
                tlClock = true;
            }
        }
    }

    @Override
    public boolean build(SignChangeActionEvent e) {
        try {
            SignBuildOptions opt = SignBuildOptions.create().setName(ChatColor.GOLD + "PIDS Information Updater");
            opt.setDescription("Update PIDS information, will trigger changes according to database");
            return opt.handle(e.getPlayer());
        } catch (Exception exception) {
            e.getPlayer().sendMessage(ChatColor.RED + "Invalid arguments!");
            e.setCancelled(true);
        }
        return true;
    }

    /// Clock loop (every tick) for all trains in trainlist.yml
    void trainlistClockLoop() {
        Set<String> trainnameset = trainlist.dataconfig.getKeys(false);
        for (String trainname : trainnameset) {
            // Subtract time
            String timepath = trainname + ".time";
            int timenow = trainlist.dataconfig.getInt(timepath);
            if (timenow > 0 && isAtZeroTick()) {
                trainlist.dataconfig.set(timepath, timenow - 1);
            }
            // If train does not exist then delete record
            TrainProperties tp = TrainProperties.get(trainname);
            if ((tp == null || tp.getHolder() == null || !tp.getHolder().isValid()) && trainname != null) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    trainlist.dataconfig.set(trainname, null);
                    tlsave = true;
                }, 1);
            }
        }
        // Save to trainlist at end once and for all
        if (tlsave) {
            trainlist.save();
            tlsave = false;
        }
        // Save to stapidslist at end once and for all
        if (splsave) {
            stapidslist.save();
            splsave = false;
        }
        // Loop every tick unless pidsrecmap is empty (i.e. no PIDS running)
        if (!pidsrecmap.isEmpty()) {
            Bukkit.getScheduler().runTaskLater(plugin, this::trainlistClockLoop, 1);
        } else {
            tlClock = false;
        }
    }
}
