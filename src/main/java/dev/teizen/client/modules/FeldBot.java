package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Feld-Bot: läuft über deine Felder, erntet alles Reife (Weizen, Karotten, Kartoffeln, Rote Bete, Netherwarzen,
 * Kakao, Melonen, Kürbisse, Zuckerrohr ab dem 2. Block), pflanzt sofort neu und sammelt alles ein.
 */
public final class FeldBot extends Module {
    private static final String CROPS = "wheat,carrots,potatoes,beetroots,nether_wart,cocoa,melon,pumpkin,sugar_cane";
    private final Setting melons = add(Setting.bool("melonenkuerbis", "Auch Melonen und Kürbisse ernten", true));
    private final Setting cane = add(Setting.bool("zuckerrohr", "Auch Zuckerrohr ernten (der unterste Block bleibt stehen)", true));

    public FeldBot() {
        super("FeldBot", Category.ABBAU, "Erntet deine Felder: läuft hin, erntet alles Reife, pflanzt neu und sammelt ein.");
    }

    private AutoMine miner() { return TeizenClient.modules().get(AutoMine.class); }

    @Override
    protected void onEnable() {
        AutoMine m = miner();
        m.targetFilter = this::ripe;
        m.nearestFirst = true;
        m.startFarm(CROPS, true);
        AutoReplant ar = TeizenClient.modules().get(AutoReplant.class);
        if (ar != null && !ar.isEnabled()) ar.setEnabled(true);
        Chat.ok("FeldBot: erntet reife Pflanzen in der Nähe und pflanzt neu. Samen/Karotten/Kartoffeln nicht wegwerfen!");
    }

    @Override
    protected void onDisable() {
        AutoMine m = miner();
        m.targetFilter = null;
        m.nearestFirst = false;
        if (m.isEnabled() && m.farmMode) m.setEnabled(false);
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        AutoMine m = miner();
        if (!m.isEnabled() || !m.farmMode) { setEnabled(false); return; }
        m.targetFilter = this::ripe;
        // geerntet (von AutoReplant oder AutoMine) -> AutoMine soll die Drops dort einsammeln
        if (mc.player.tickCount % 4 == 0) {
            java.util.Set<BlockPos> now = new java.util.HashSet<>();
            BlockPos c = mc.player.blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-7, -3, -7), c.offset(7, 3, 7))) if (ripe(p)) now.add(p.immutable());
            for (BlockPos p : ripeSeen) if (!now.contains(p)) m.noteBreak(p);
            ripeSeen = now;
        }
    }

    private java.util.Set<BlockPos> ripeSeen = new java.util.HashSet<>();

    /** Reif und erntbar? */
    public boolean ripe(BlockPos p) {
        BlockState s = mc.level.getBlockState(p);
        if (s.getBlock() instanceof CropBlock c) return c.isMaxAge(s);
        if (s.getBlock() instanceof NetherWartBlock) return s.getValue(NetherWartBlock.AGE) >= 3;
        if (s.getBlock() instanceof CocoaBlock) return s.getValue(CocoaBlock.AGE) >= 2;
        if (s.is(Blocks.MELON) || s.is(Blocks.PUMPKIN)) return melons.on();
        if (s.is(Blocks.SUGAR_CANE)) return cane.on() && mc.level.getBlockState(p.below()).is(Blocks.SUGAR_CANE);
        return false;
    }

    @Override
    public String info() {
        AutoMine m = miner();
        return m.isEnabled() ? m.info() : "";
    }
}
