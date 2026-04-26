package alexthw.eidolon_repraised.api.ritual;

import alexthw.eidolon_repraised.Eidolon;
import alexthw.eidolon_repraised.util.ColorUtil;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import org.joml.Vector3d;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public abstract class Ritual implements Cloneable {
    ResourceLocation name = null;
    final int color;
    final ResourceLocation symbol;
    final List<IRequirement> stepRequirements = new ArrayList<>();
    final List<IRequirement> continuousRequirements = new ArrayList<>();

    public Ritual(ResourceLocation symbol, float r, float g, float b) {
        this.symbol = symbol;
        this.color = ColorUtil.packColor(255, (int) (r * 255), (int) (g * 255), (int) (b * 255));
    }

    public Ritual(ResourceLocation symbol, int color) {
        this.symbol = symbol;
        this.color = color;
    }

    public Ritual(ResourceLocation symbol, int color, ResourceLocation name) {
        this.symbol = symbol;
        this.color = color;
        this.name = name;
    }

    public ResourceLocation getSymbol() {
        return this.symbol;
    }

    public Component getName() {
        return Component.translatable(this.getRegistryName().getNamespace() + ".ritual." + this.getRegistryName().getPath());
    }

    public Ritual setRegistryName(String domain, String path) {
        this.name = ResourceLocation.fromNamespaceAndPath(domain,path );
        return this;
    }

    public Ritual setRegistryName(ResourceLocation name) {
        this.name = name;
        return this;
    }

    public ResourceLocation getRegistryName() {
        return this.name;
    }

    public Ritual addRequirement(IRequirement requirement) {
        stepRequirements.add(requirement);
        return this;
    }

    public Ritual addRequirements(List<IRequirement> requirements) {
        stepRequirements.addAll((requirements));
        return this;
    }

    public void sortRequirements() {
        stepRequirements.sort((a, b) -> b.getPriority() - a.getPriority());
    }

    public Ritual addInvariant(IRequirement requirement) {
        continuousRequirements.add(requirement);
        return this;
    }

    public Ritual addInvariants(List<IRequirement> requirements) {
        continuousRequirements.addAll(requirements);
        return this;
    }

    public int getColor() {
        return color;
    }

    public float getRed() {
        return ColorUtil.getRed(color) / 255.0f;
    }

    public float getGreen() {
        return ColorUtil.getGreen(color) / 255.0f;
    }

    public float getBlue() {
        return ColorUtil.getBlue(color) / 255.0f;
    }

    public List<IRequirement> getRequirements() {
        return stepRequirements;
    }

    public List<IRequirement> getInvariants() {
        return continuousRequirements;
    }

    @SuppressWarnings("MethodDoesntCallSuperMethod")
    @Override
    public Ritual clone() {
        return cloneRitual().addInvariants(this.getInvariants()).setRegistryName(getRegistryName());
    }

    public abstract Ritual cloneRitual();

    public enum SetupResult {
        FAIL,
        PASS,
        SUCCEED
    }

    public enum RitualResult {
        PASS,
        TERMINATE
    }

    public SetupResult setup(Level world, BlockPos pos, int step) {
        if (step >= stepRequirements.size()) return SetupResult.SUCCEED;
        for (IRequirement req : continuousRequirements) {
            RequirementInfo info = req.isMet(this, world, pos);
            if (!info.isMet()) return SetupResult.FAIL;
            else req.whenMet(this, world, pos, info);
        }
        IRequirement req = stepRequirements.get(step);
        RequirementInfo info = req.isMet(this, world, pos);
        if (!info.isMet()) return SetupResult.FAIL;
        else req.whenMet(this, world, pos, info);
        return SetupResult.PASS;
    }

    public AABB getSearchBounds(BlockPos pos) {
        return getDefaultBounds(pos);
    }

    public static AABB getDefaultBounds(BlockPos pos) {
        return new AABB(pos.getX() - 8, pos.getY() - 6, pos.getZ() - 8, pos.getX() + 9, pos.getY() + 11, pos.getZ() + 9);
    }

    public RitualResult tick(Level world, BlockPos pos) {
        return RitualResult.PASS;
    }

    public RitualResult start(Level world, BlockPos pos) {
        return RitualResult.PASS;
    }

    public static <T> List<T> getTilesWithinAABB(Class<T> type, Level world, AABB bb) {
        SubLevelAccess existing = SableCompanion.INSTANCE.getContaining(world, bb.getCenter());
        BoundingBox3d sourceAABB = new BoundingBox3d(bb);
        BoundingBox3d globalAABB = new BoundingBox3d(sourceAABB);
        if (existing != null) {
            globalAABB = globalAABB.transform(existing.logicalPose(), globalAABB);
        }

        List<T> tileList = new ArrayList<>();

        for (SubLevelAccess level : SableCompanion.INSTANCE.getAllIntersecting(world, globalAABB)) {
            Pose3dc pose = level.logicalPose();
            BoundingBox3d localAABB = globalAABB.transformInverse(pose, new BoundingBox3d());

            for (int i = (int)Math.floor(localAABB.minX); i < (int)Math.ceil(localAABB.maxX) + 16; i += 16) {
                for (int j = (int)Math.floor(localAABB.minZ); j < (int)Math.ceil(localAABB.maxZ) + 16; j += 16) {
                    // Eidolon.LOG.info("Scanning sub chunk containing {}, {}", i, j);
                    ChunkAccess c = world.getChunk(new BlockPos(i, 0, j));
                    Set<BlockPos> tiles = c.getBlockEntitiesPos();
                    for (BlockPos p : tiles) {
                        BlockEntity t = world.getBlockEntity(p);
                        if (type.isInstance(t)) {
                            Vector3d global = new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
                            global = pose.transformPosition(global, global);
                            if (globalAABB.contains(global)) {
                                tileList.add(type.cast(t));
                            }
                        }
                    }
                }
            }
        }

        for (int i = (int)Math.floor(globalAABB.minX); i < (int)Math.ceil(globalAABB.maxX) + 16; i += 16) {
            for (int j = (int)Math.floor(globalAABB.minZ); j < (int)Math.ceil(globalAABB.maxZ) + 16; j += 16) {
                // Eidolon.LOG.info("Scanning chunk containing {}, {}", i, j);
                ChunkAccess c = world.getChunk(new BlockPos(i, 0, j));
                Set<BlockPos> tiles = c.getBlockEntitiesPos();
                for (BlockPos p : tiles) {
                    Vector3d global = new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
                    if (globalAABB.contains(global)) {
                        BlockEntity t = world.getBlockEntity(p);
                        if (type.isInstance(t)) tileList.add(type.cast(t));
                    }
                }
            }
        }
        // Eidolon.LOG.info("Found {} nearby tile entities!", tileList.size());

        return tileList;
    }


}
