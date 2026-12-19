package com.novasmp.moderation;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class NovaModeration extends JavaPlugin implements Listener, TabExecutor {
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final Map<UUID, PermissionAttachment> voiceAttachments = new ConcurrentHashMap<>();
    private final Set<UUID> chatMuted = ConcurrentHashMap.newKeySet();
    private final Set<UUID> voiceMuted = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> chatMuteExpiry = new ConcurrentHashMap<>();
    private final Map<UUID, Long> tempBanExpiry = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> histories = new ConcurrentHashMap<>();
    private File dataFile;
    private YamlConfiguration data;

    @Override public void onEnable() {
        saveDefaultConfig(); loadData();
        for (String name : List.of("kick","ban","tempban","unban","mute","tempmute","unmute","vcmute","vcunmute","staffchat","history")) {
            Objects.requireNonNull(getCommand(name)).setExecutor(this);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        for (Player p : Bukkit.getOnlinePlayers()) applyVoiceMute(p);
        getLogger().info("NovaModeration enabled. Simple Voice Chat present: " + Bukkit.getPluginManager().isPluginEnabled("voicechat"));
    }

    @Override public void onDisable() { saveData(); voiceAttachments.values().forEach(PermissionAttachment::remove); }

    private void loadData() {
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        dataFile = new File(getDataFolder(), "data.yml"); data = YamlConfiguration.loadConfiguration(dataFile);
        for (String s : data.getStringList("chat-muted")) try { chatMuted.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) {}
        for (String s : data.getStringList("voice-muted")) try { voiceMuted.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) {}
        ConfigurationSection exp = data.getConfigurationSection("chat-expiry");
        if (exp != null) for (String k : exp.getKeys(false)) try { chatMuteExpiry.put(UUID.fromString(k), exp.getLong(k)); } catch (IllegalArgumentException ignored) {}
        ConfigurationSection bans = data.getConfigurationSection("temp-ban-expiry");
        if (bans != null) for (String k : bans.getKeys(false)) try { tempBanExpiry.put(UUID.fromString(k), bans.getLong(k)); } catch (IllegalArgumentException ignored) {}
        ConfigurationSection hist = data.getConfigurationSection("history");
        if (hist != null) for (String k : hist.getKeys(false)) try { histories.put(UUID.fromString(k), new ArrayList<>(hist.getStringList(k))); } catch (IllegalArgumentException ignored) {}
    }
    private void saveData() {
        data.set("chat-muted", chatMuted.stream().map(UUID::toString).toList());
        data.set("voice-muted", voiceMuted.stream().map(UUID::toString).toList());
        data.set("chat-expiry", null); chatMuteExpiry.forEach((k,v) -> data.set("chat-expiry."+k, v));
        data.set("temp-ban-expiry", null); tempBanExpiry.forEach((k,v) -> data.set("temp-ban-expiry."+k, v));
        data.set("history", null); histories.forEach((k,v) -> data.set("history."+k, v));
        try { data.save(dataFile); } catch (IOException e) { getLogger().severe("Could not save moderation data: " + e.getMessage()); }
    }
    private Component msg(String text) { return mm.deserialize(getConfig().getString("prefix", "<gradient:#D8B4FE:#7E22CE><bold>Nova SMP</bold></gradient> » ") + text); }
    private void send(CommandSender to, String text) { to.sendMessage(msg(text)); }
    private void broadcast(String text) { Bukkit.broadcast(msg(text)); }
    private String join(String[] a, int start) { return String.join(" ", Arrays.copyOfRange(a, start, a.length)); }
    private String durationText(long ms) { long s=ms/1000; if(s<60)return s+"s"; long m=s/60;if(m<60)return m+"m";long h=m/60;if(h<24)return h+"h";return (h/24)+"d"; }
    private long parseDuration(String s) {
        try { long n=Long.parseLong(s.substring(0,s.length()-1)); return Math.multiplyExact(n, switch(s.substring(s.length()-1).toLowerCase(Locale.ROOT)){case "s"->1000L;case "m"->60000L;case "h"->3600000L;case "d"->86400000L;case "w"->604800000L;default->throw new IllegalArgumentException();}); }
        catch (Exception e) { return -1; }
    }
    private void record(UUID id, String line) { List<String> l=histories.computeIfAbsent(id,k->new ArrayList<>()); l.add(0, "["+new Date()+"] "+line); if(l.size()>20) l.remove(l.size()-1); saveData(); }
    private int rank(Player p) {
        if (p.isOp()) return 100;
        int best=0; ConfigurationSection sec=getConfig().getConfigurationSection("rank-weights");
        if(sec!=null) for(String perm:sec.getKeys(false)) if(p.hasPermission(perm)) best=Math.max(best,sec.getInt(perm));
        return best;
    }
    private boolean allowed(CommandSender sender, String node) { if (!(sender instanceof Player p)) return true; if (p.hasPermission("nova.staff.*") || p.hasPermission(node)) return true; send(sender,"<red>You don't have permission to do that."); return false; }
    private boolean canModerate(CommandSender sender, Player target) {
        if (!(sender instanceof Player actor)) return true;
        if (actor.getUniqueId().equals(target.getUniqueId())) { send(sender,"<red>You cannot moderate yourself."); return false; }
        if (target.isOp() && !actor.isOp()) { send(sender,"<red>You cannot moderate an operator."); return false; }
        if (rank(target) >= rank(actor)) { send(sender,"<red>You cannot moderate someone with an equal or higher staff rank."); return false; }
        return true;
    }
    private Player target(String name) { return Bukkit.getPlayerExact(name); }
    private void applyVoiceMute(Player p) {
        PermissionAttachment old=voiceAttachments.remove(p.getUniqueId()); if(old!=null) old.remove();
        if(voiceMuted.contains(p.getUniqueId())) { PermissionAttachment a=p.addAttachment(this); a.setPermission("voicechat.speak", false); voiceAttachments.put(p.getUniqueId(),a); }
    }
    @EventHandler public void onJoin(PlayerJoinEvent e) {
        Player p=e.getPlayer(); long now=System.currentTimeMillis();
        Long exp=tempBanExpiry.get(p.getUniqueId());
        if(exp!=null) { if(exp<=now) { tempBanExpiry.remove(p.getUniqueId()); Bukkit.getBanList(BanList.Type.NAME).pardon(p.getName()); saveData(); } else { Bukkit.getScheduler().runTask(this,()->p.kick(msg("<red>You are temporarily banned.</red> <gray>Time remaining: "+durationText(exp-now)))); return; } }
        Long muteExp=chatMuteExpiry.get(p.getUniqueId()); if(muteExp!=null && muteExp<=now){chatMuteExpiry.remove(p.getUniqueId());chatMuted.remove(p.getUniqueId());saveData();}
        applyVoiceMute(p);
    }
    @EventHandler public void onChat(AsyncPlayerChatEvent e) {
        UUID id=e.getPlayer().getUniqueId(); Long exp=chatMuteExpiry.get(id);
        if(exp!=null && exp<=System.currentTimeMillis()){chatMuteExpiry.remove(id);chatMuted.remove(id);saveData();}
        if(chatMuted.contains(id)){e.setCancelled(true); Bukkit.getScheduler().runTask(this,()->send(e.getPlayer(),"<red>You are muted and cannot send messages."));}
    }
    @Override public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String cmd=c.getName().toLowerCase(Locale.ROOT);
        if(cmd.equals("staffchat")){ if(!allowed(s,"nova.staff.chat"))return true; if(a.length==0){send(s,"<gray>Usage: /staffchat <message>");return true;} Component m=msg("<light_purple>[Staff] <white>"+s.getName()+": <gray>"+mm.escapeTags(join(a,0))); for(Player p:Bukkit.getOnlinePlayers())if(p.hasPermission("nova.staff.chat")||p.hasPermission("nova.staff.*"))p.sendMessage(m); if(!(s instanceof Player))s.sendMessage(m); return true; }
        if(cmd.equals("history")){if(!allowed(s,"nova.staff.history"))return true;if(a.length<1){send(s,"<gray>Usage: /history <player>");return true;}OfflinePlayer op=Bukkit.getOfflinePlayer(a[0]);List<String> h=histories.getOrDefault(op.getUniqueId(),List.of());send(s,"<light_purple>Moderation history for <white>"+a[0]);if(h.isEmpty())send(s,"<gray>No recorded punishments.");else h.forEach(x->send(s,"<dark_gray>• <gray>"+mm.escapeTags(x)));return true;}
        String node=switch(cmd){case "kick"->"nova.staff.kick";case "ban","tempban","unban"->"nova.staff.ban";case "mute","tempmute","unmute"->"nova.staff.mute";case "vcmute","vcunmute"->"nova.staff.voice";default->"nova.staff.*";}; if(!allowed(s,node))return true;
        if(cmd.equals("unban")){if(a.length<1){send(s,"<gray>Usage: /unban <player>");return true;} Bukkit.getBanList(BanList.Type.NAME).pardon(a[0]); OfflinePlayer op=Bukkit.getOfflinePlayer(a[0]);tempBanExpiry.remove(op.getUniqueId());record(op.getUniqueId(),"Unbanned by "+s.getName());broadcast("<green>"+a[0]+" has been unbanned by <white>"+s.getName()+"<green>.");return true;}
        if(a.length<(cmd.equals("kick")||cmd.equals("ban")||cmd.equals("mute")||cmd.equals("vcmute")?2:cmd.equals("tempban")||cmd.equals("tempmute")?3:1)){send(s,"<gray>Usage: /"+cmd+" <player> "+(cmd.startsWith("temp")?"<duration> ":"")+"<reason>");return true;}
        Player p=target(a[0]); if(p==null){send(s,"<red>That player must be online for this command.");return true;} if(!canModerate(s,p))return true;
        String reason=join(a,cmd.equals("tempban")||cmd.equals("tempmute")?2:1); if(reason.isBlank())reason="No reason specified";
        switch(cmd){
            case "kick"->{record(p.getUniqueId(),"Kicked by "+s.getName()+": "+reason);p.kick(msg("<red>You have been kicked from Nova SMP.</red>\n<gray>Reason: "+mm.escapeTags(reason)+"\n<gray>Staff: "+s.getName()));broadcast("<white>"+p.getName()+" <red>was kicked by <white>"+s.getName()+"<red>. <gray>Reason: "+mm.escapeTags(reason));}
            case "ban","tempban"->{long end=0;if(cmd.equals("tempban")){long d=parseDuration(a[1]);if(d<=0){send(s,"<red>Invalid duration. Use 30m, 2h, 7d, etc.");return true;}end=System.currentTimeMillis()+d;tempBanExpiry.put(p.getUniqueId(),end);} Bukkit.getBanList(BanList.Type.NAME).addBan(p.getName(),"Nova SMP | "+reason,end>0?new Date(end):null,s.getName());record(p.getUniqueId(),(cmd.equals("ban")?"Banned":"Temp-banned")+" by "+s.getName()+": "+reason);p.kick(msg("<red>You have been "+(cmd.equals("ban")?"banned":"temporarily banned")+" from Nova SMP.</red>\n<gray>Reason: "+mm.escapeTags(reason)+(end>0?"\n<gray>Duration: "+durationText(end-System.currentTimeMillis()):"")+"\n<gray>Staff: "+s.getName()));broadcast("<white>"+p.getName()+" <red>was "+(cmd.equals("ban")?"banned":"temporarily banned")+" by <white>"+s.getName()+"<red>. <gray>Reason: "+mm.escapeTags(reason));}
            case "mute","tempmute"->{long end=0;if(cmd.equals("tempmute")){long d=parseDuration(a[1]);if(d<=0){send(s,"<red>Invalid duration. Use 30m, 2h, 7d, etc.");return true;}end=System.currentTimeMillis()+d;chatMuteExpiry.put(p.getUniqueId(),end);}chatMuted.add(p.getUniqueId());record(p.getUniqueId(),"Chat muted by "+s.getName()+": "+reason);send(p,"<red>You have been "+(cmd.equals("mute")?"muted":"temporarily muted")+" in chat. <gray>Reason: "+mm.escapeTags(reason));send(s,"<green>Muted "+p.getName()+".");}
            case "unmute"->{chatMuted.remove(p.getUniqueId());chatMuteExpiry.remove(p.getUniqueId());record(p.getUniqueId(),"Chat unmuted by "+s.getName());send(p,"<green>Your Nova SMP chat mute has been removed.");send(s,"<green>Unmuted "+p.getName()+".");}
            case "vcmute"->{voiceMuted.add(p.getUniqueId());applyVoiceMute(p);record(p.getUniqueId(),"Voice muted by "+s.getName()+": "+reason);send(p,"<red>Your voice chat has been muted. <gray>Reason: "+mm.escapeTags(reason));send(s,"<green>Voice-muted "+p.getName()+".");}
            case "vcunmute"->{voiceMuted.remove(p.getUniqueId());applyVoiceMute(p);record(p.getUniqueId(),"Voice unmuted by "+s.getName());send(p,"<green>Your voice chat mute has been removed.");send(s,"<green>Voice-unmuted "+p.getName()+".");}
        }
        saveData();return true;
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) { if(args.length==1 && !c.getName().equalsIgnoreCase("staffchat"))return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(n->n.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))).toList(); return List.of(); }
}
