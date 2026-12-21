package cam72cam.mod.entity;

import cam72cam.mod.entity.sync.EntitySync;
import cam72cam.mod.world.World;
import net.minecraft.entity.DataWatcher;
import net.minecraft.util.MathHelper;

import java.util.List;

/**
 * Implement to create a custom modded entity
 *
 * Wrapper around ModdedEntity for internal functionality
 */
public class CustomEntity extends Entity {
    /** Internal MC construct.  Do not use directly */
    public ModdedEntity internal;

    /** Data that is automatically synchronized from server to client on tick */
    public final EntitySync sync;

    /** Do not use directly.  Construct via world on ModdedEntity load */
    protected CustomEntity() {
        super(null);
        this.sync = new EntitySync(this);
    }

    public boolean isImmuneToFire() {
        return false;
    }

    public float getCollisionReduction() {
        return 0;
    }

    public boolean canBePushed() {
        return true;
    }

    /** Start a fresh render interval after a spawn or authoritative correction. */
    protected void resetInterpolation() {
        internal.lastTickPosX = internal.prevPosX = internal.posX;
        internal.lastTickPosY = internal.prevPosY = internal.posY;
        internal.lastTickPosZ = internal.prevPosZ = internal.posZ;
        internal.prevRotationYaw = internal.rotationYaw;
        internal.prevRotationPitch = internal.rotationPitch;
        internal.getDataWatcher().updateObject(ModdedEntity.PREV_ROLL, getRotationRoll());
    }

    public boolean allowsDefaultMovement() {
        return true;
    }

    /**
     * So I did not want to have to pass ModdedEntity into the constructor of each custom entity.
     * That approach is leaky and directly exposes implementation details.
     * 
     * Instead this is a pseudo post-constuctor that is fired directly after the custom entity has been
     * constructed via EntityRegistry.
     * 
     * @see EntityRegistry#create 
     */
    CustomEntity setup(ModdedEntity entity) {
        super.internal = entity;
        this.internal = entity;
        return this;
    }

    /** Allow entities to refuse to load.  If a non-null value is passed we error out */
    public String tryJoinWorld() {
        return null;
    }

    @Override
    public int getPassengerCount() {
        return internal.getPassengerCount();
    }

    @Override
    public void addPassenger(cam72cam.mod.entity.Entity passenger) {
        if (passenger.getRiding() instanceof CustomEntity) {
            // If they are already riding a custom passenger, don't fire the dismount handler directly
            ((ModdedEntity)passenger.getRiding().internal).moveRiderTo(passenger, this);
        } else {
            internal.addPassenger(passenger.internal);
        }
    }

    @Override
    public boolean isPassenger(cam72cam.mod.entity.Entity passenger) {
        return internal.isPassenger(passenger);
    }

    @Override
    public void removePassenger(Entity entity) {
        internal.removePassenger(entity);
    }

    @Override
    public List<Entity> getPassengers() {
        return internal.getActualPassengers();
    }

    @Override
    public float getRotationRoll() {
        return internal.getDataWatcher().getWatchableObjectFloat(ModdedEntity.ROLL);
    }

    @Override
    public float getRotationRoll(float partialTicks) {
        float prev = getPrevRotationRoll();
        return prev + (getRotationRoll() - prev) * Math.max(0, Math.min(1, partialTicks));
    }

    @Override
    public void setRotationRoll(float roll) {
        DataWatcher dataManager = internal.getDataWatcher();
        float prevRoll = dataManager.getWatchableObjectFloat(ModdedEntity.ROLL);
        while (roll - prevRoll < -180.0F)
        {
            prevRoll -= 360.0F;
        }
        while (roll - prevRoll >= 180.0F)
        {
            prevRoll += 360.0F;
        }
        dataManager.updateObject(ModdedEntity.PREV_ROLL, prevRoll);
        dataManager.updateObject(ModdedEntity.ROLL, roll);
    }

    public float getPrevRotationRoll() {
        return internal.getDataWatcher().getWatchableObjectFloat(ModdedEntity.PREV_ROLL);
    }
}
