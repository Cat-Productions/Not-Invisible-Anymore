package com.smallcraft.notinvisibleanymore;

import com.google.common.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelType;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

/**
 * Client-side mod that makes invisibility render as 50% opacity locally.
 */
@Mod(NotInvisibleAnymore.MOD_ID)
public final class NotInvisibleAnymore {
    public static final String MOD_ID = "notinvisibleanymore";

    private static final ContextKey<Boolean> INVISIBLE_EFFECT = new ContextKey<>(
            Identifier.fromNamespaceAndPath(MOD_ID, "invisible_effect"));

    public NotInvisibleAnymore(IEventBus modBus) {
        modBus.addListener(NotInvisibleAnymore::registerRenderStateModifiers);
        modBus.addListener(NotInvisibleAnymore::addLayers);
    }

    @SubscribeEvent
    public static void registerRenderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(
                new TypeToken<LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?>>() {},
                (entity, state) -> state.setRenderData(INVISIBLE_EFFECT, entity.isInvisible())
        );
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (EntityType<?> entityType : event.getEntityTypes()) {
            EntityRenderer<?, ?> renderer = event.getRenderer(entityType);

            if (renderer instanceof LivingEntityRenderer<?, ?, ?> livingRenderer) {
                addLayerToLivingWildcard(livingRenderer);
            }
        }

        for (PlayerModelType skin : event.getSkins()) {
            AvatarRenderer<AbstractClientPlayer> playerRenderer = event.getPlayerRenderer(skin);

            if (playerRenderer != null) {
                addLayerToAvatar(playerRenderer);
            }
        }
    }

    /**
     * Wildcard entry point — accepts the captured wildcard from the instanceof check.
     * Delegates immediately to the typed helper so the compiler can capture S and M.
     * This two-step is required because Java cannot pass a wildcard-typed value directly
     * to a generic method that uses those wildcards as named type parameters.
     */
    @SuppressWarnings("unchecked")
    private static void addLayerToLivingWildcard(LivingEntityRenderer<?, ?, ?> renderer) {
        addLayerToLiving(
                (LivingEntityRenderer<LivingEntity, LivingEntityRenderState, EntityModel<LivingEntityRenderState>>) renderer
        );
    }

    /**
     * Typed helper — now that S and M are named, addLayer() type-checks cleanly.
     */
    private static <T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<S>>
    void addLayerToLiving(LivingEntityRenderer<T, S, M> renderer) {
        renderer.addLayer(new InvisibleOpacityLayer<>(renderer));
    }

    /**
     * AvatarRenderer<P> extends LivingEntityRenderer<P, AvatarRenderState, PlayerModel>.
     * AvatarRenderState is a subtype of LivingEntityRenderState, so the invariant S slot
     * prevents a direct cast. The double-hop through the raw wildcard form is safe at runtime
     * because InvisibleOpacityLayer only reads fields defined on LivingEntityRenderState itself.
     */
    @SuppressWarnings("unchecked")
    private static void addLayerToAvatar(AvatarRenderer<AbstractClientPlayer> renderer) {
        addLayerToLiving(
                (LivingEntityRenderer<AbstractClientPlayer, LivingEntityRenderState, EntityModel<LivingEntityRenderState>>)
                (LivingEntityRenderer<?, ?, ?>) renderer
        );
    }

    /**
     * Render layer that re-draws the entity at 50% alpha when invisible.
     *
     * @param <S> the render state type — must extend LivingEntityRenderState
     * @param <M> the model type
     */
    private static final class InvisibleOpacityLayer<
            S extends LivingEntityRenderState,
            M extends EntityModel<S>>
            extends RenderLayer<S, M> {

        private final LivingEntityRenderer<?, S, M> renderer;

        private InvisibleOpacityLayer(LivingEntityRenderer<?, S, M> renderer) {
            super(renderer);
            this.renderer = renderer;
        }

        @Override
        public void submit(PoseStack poseStack,
                           SubmitNodeCollector collector,
                           int lightCoords,
                           S renderState,
                           float yRot,
                           float xRot) {

            Boolean invisible = renderState.getRenderDataOrDefault(INVISIBLE_EFFECT, Boolean.FALSE);

            if (!Boolean.TRUE.equals(invisible)) {
                return;
            }

            Identifier texture = this.renderer.getTextureLocation(renderState);
            RenderType renderType = RenderTypes.entityTranslucent(texture);

            // Submit the model with 50% alpha (0x80 alpha in ARGB 0x80FFFFFF).
            collector.order(1).submitModel(
                    this.renderer.getModel(),
                    renderState,
                    poseStack,
                    renderType,
                    lightCoords,
                    OverlayTexture.NO_OVERLAY,
                    0x80FFFFFF,
                    (TextureAtlasSprite) null,
                    0,
                    null
            );
        }
    }
}