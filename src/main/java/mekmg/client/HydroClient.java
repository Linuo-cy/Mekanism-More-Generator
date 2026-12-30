package mekmg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import mekmg.MekMG;
import mekmg.machine.hydro.DriveShaftBlockEntity;
import mekmg.machine.hydro.HydroBlock;
import mekmg.machine.hydro.HydroRegistry;
import mekmg.machine.hydro.HydroTier;
import mekmg.machine.hydro.RotorMaterial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

@EventBusSubscriber(modid = MekMG.MODID, value = Dist.CLIENT)
public final class HydroClient {
    private static final RotorMaterial[] MATERIALS = RotorMaterial.values();
    private static final ModelResourceLocation[][] MODELS =
            new ModelResourceLocation[HydroTier.values().length][MATERIALS.length + 1];

    static {
        for (var tier : HydroTier.values()) {
            var row = MODELS[tier.ordinal()];
            row[0] = model(tier, "drive_shaft");
            for (var m : MATERIALS) row[m.ordinal() + 1] = model(tier, m.id + "_rotor");
        }
    }

    private static ModelResourceLocation model(HydroTier tier, String name) {
        return ModelResourceLocation.standalone(
                ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "block/" + tier.prefix + name));
    }

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional event) {
        for (var row : MODELS) for (var id : row) event.register(id);
    }

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent event) {
        event.register(HydroRegistry.MENU.get(), HydroScreen::new);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HydroRegistry.SHAFT_BE.get(), context -> new ShaftRenderer());
    }

    private static final class ShaftRenderer implements BlockEntityRenderer<DriveShaftBlockEntity> {
        @Override
        public AABB getRenderBoundingBox(DriveShaftBlockEntity shaft) {
            return new AABB(shaft.getBlockPos()).inflate(shaft.tier.radius);
        }

        @Override
        public void render(DriveShaftBlockEntity shaft, float partial, PoseStack pose,
                           MultiBufferSource buffers, int light, int overlay) {
            var models = MODELS[shaft.tier.ordinal()];
            var facing = shaft.getBlockState().getValue(HydroBlock.FACING);
            pose.pushPose();
            pose.translate(.5, .5, .5);
            pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partial, shaft.previousAngle, shaft.angle)));
            draw(models[0], pose, buffers, light, overlay);
            if (shaft.visual() >= 0 && shaft.visual() < MATERIALS.length) {
                // Both end faces sit at z=2/16 after scaling. Keep the rotor cap just ahead of the shaft key.
                pose.translate(0, 0, -1.0 / 128);
                if (shaft.tier == HydroTier.LARGE) pose.scale(2, 2, 2);
                draw(models[shaft.visual() + 1], pose, buffers, light, overlay);
            }
            pose.popPose();
        }

        private static void draw(ModelResourceLocation id, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            var mc = Minecraft.getInstance();
            pose.pushPose();
            pose.translate(-.5, -.5, -.5);
            mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()),
                    null, mc.getModelManager().getModel(id), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.cutout());
            pose.popPose();
        }
    }
}
