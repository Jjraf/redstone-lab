package cc;
import java.io.*; import java.nio.file.*; import java.util.*;
import org.bukkit.*; import org.bukkit.block.*; import org.bukkit.block.data.*; import org.bukkit.block.data.type.Switch; import org.bukkit.entity.*; import org.bukkit.inventory.*; import org.bukkit.plugin.java.JavaPlugin;
public class CobbleCheck extends JavaPlugin {
  World w; int ox = 8, oy = 120, oz = 8; List<String[]> plan = new ArrayList<>(); String tag;
  record Step(String name, int ticks, int swing, boolean drops, boolean run) {}
  List<Step> steps = List.of(new Step("idle", 200, -1, false, false), new Step("start", 200, -1, false, true), new Step("warm", 300, 0, false, true), new Step("raw", 3000, 0, false, true),
    new Step("warm", 300, 7, false, true), new Step("swing 7 a", 4200, 7, false, true), new Step("swing 7 b", 8400, 7, false, true), new Step("swing 6", 4200, 6, false, true), new Step("swing 8", 4000, 8, false, true),
    new Step("pause", 400, -1, false, true), new Step("swing 7 after pause", 4200, 7, false, true), new Step("off", 100, -1, false, false), new Step("on", 100, -1, false, true), new Step("swing 7 after restart", 4200, 7, false, true),
    new Step("warm drops", 3000, 7, true, true), new Step("drops", 6000, 7, true, true), new Step("refill", 400, -1, false, true), new Step("stop", 200, -1, false, false));
  int si = 0, t = 0; long mined, stored; int full, cuts, none; int[] hist = new int[10];
  void log(String s) { System.out.println("[RL-TEST] " + tag + " " + s); }
  Block at(int x, int y, int z) { return w.getBlockAt(ox + x, oy + y, oz + z); }
  public void onEnable() { Bukkit.getScheduler().runTaskLater(this, () -> { try { begin(); } catch (Throwable e) { e.printStackTrace(); log("ERR " + e); Bukkit.shutdown(); } }, 40); }
  void begin() throws Exception {
    tag = System.getProperty("cc.tag", "?"); w = Bukkit.getWorlds().get(0);
    log(Bukkit.getVersion());
    for (int cx = -2; cx <= 4; cx++) for (int cz = -2; cz <= 4; cz++) { w.addPluginChunkTicket(cx, cz, this); w.setChunkForceLoaded(cx, cz, true); }
    for (String l : Files.readAllLines(Path.of(System.getProperty("cc.build")))) plan.add(l.split(" ", 4));
    for (String[] p : plan) at(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])).setBlockData(Bukkit.createBlockData(p[3]), false);
    diff("pasted");
    Bukkit.getScheduler().runTaskTimer(this, this::step, 1, 1);
    Bukkit.getServerTickManager().requestGameToSprint(steps.stream().mapToInt(Step::ticks).sum() + 200);
  }
  void diff(String n) { int c = 0; StringBuilder b = new StringBuilder(); for (String[] p : plan) { Block k = at(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])); Material m = Bukkit.createBlockData(p[3]).getMaterial(); if (k.getType() != m) { c++; if (c < 12) b.append(m).append("->").append(k.getType()).append("@").append(p[0]).append(",").append(p[1]).append(",").append(p[2]).append(" "); } } log(n + ": " + c + " changed " + b); }
  void lever(boolean run) { Block l = at(14, 3, 6); Switch d = (Switch) l.getBlockData(); if (d.isPowered() == !run) return; d.setPowered(!run); l.setBlockData(d, true); var lvl = ((org.bukkit.craftbukkit.CraftWorld) w).getHandle(); var q = new net.minecraft.core.BlockPos(ox + 14, oy + 3, oz + 6); lvl.updateNeighborsAt(q, net.minecraft.world.level.block.Blocks.LEVER); lvl.updateNeighborsAt(q.above(), net.minecraft.world.level.block.Blocks.LEVER); }
  long boxes() { long n = 0; for (int x = 7; x < 10; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 6; z++) if (at(x, y, z).getState(false) instanceof Container c) { Inventory v = c instanceof Chest h ? h.getBlockInventory() : c.getInventory(); for (ItemStack i : v.getContents()) if (i != null) n += i.getAmount(); v.clear(); } return n; }
  void step() { try {
    Step s = steps.get(si);
    if (t == 0) { lever(s.run); mined = stored = 0; full = cuts = none = 0; hist = new int[10]; if (s.drops) boxes(); }
    if (s.swing >= 0 && (s.swing == 0 || t % s.swing == 0)) { boolean hit = false;
      for (int z = 1; z < 6; z++) { if (s.swing > 0 && at(8, 4, z).getType() != Material.COBBLESTONE) continue; int n = 0;
        for (int x = 7; x < 10; x++) for (int y = 3; y < 6; y++) { Block b = at(x, y, z); if (b.getType() == Material.COBBLESTONE) { n++; if (s.drops) b.breakNaturally(new ItemStack(Material.NETHERITE_PICKAXE)); else b.setType(Material.AIR, true); } }
        mined += n; hist[n]++; hit = true; if (n > 0) cuts++; if (n == 9) full++; if (s.swing > 0) break; }
      if (!hit) none++; }
    if (s.drops && t % 1500 == 1499) stored += boxes();
    if (++t >= s.ticks) {
      if (s.drops) stored += boxes();
      if (s.swing >= 0) log(s.name + ": " + mined + " in " + s.ticks + " gt = " + mined * 72000 / s.ticks + "/h, full 9s " + (cuts == 0 ? 0 : 100 * full / cuts) + "% " + (s.swing > 0 ? Arrays.toString(hist) + " nothing " + none : "") + (s.drops ? " | stored " + stored + " = " + 100 * stored / Math.max(1, mined) + "%" : ""));
      int lava = 0; for (String[] p : plan) if (p[3].contains("lava") && at(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])).getType() == Material.LAVA) lava++;
      if (s.swing >= 0 && lava != 30) log("LAVA LEFT " + lava);
      if (si < 3) log(s.name + " torch " + at(14, 4, 7).getBlockData().getAsString() + " lever " + at(14, 3, 6).getBlockData().getAsString() + " game time " + w.getGameTime());
      t = 0; if (++si >= steps.size()) { diff("afterwards"); log("DONE"); si = 0; Bukkit.getScheduler().cancelTasks(this); Bukkit.shutdown(); }
    } } catch (Throwable e) { e.printStackTrace(); log("ERR " + e); Bukkit.getScheduler().cancelTasks(this); Bukkit.shutdown(); } }
}
