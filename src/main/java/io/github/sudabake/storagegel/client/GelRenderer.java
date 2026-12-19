package io.github.sudabake.storagegel.client;

import io.github.sudabake.storagegel.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Quaternionf;

@EventBusSubscriber(modid="storagegel",value=Dist.CLIENT)
public final class GelRenderer implements BlockEntityRenderer<GelEntity> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(StorageGel.TYPE.get(),ctx->new GelRenderer());
    }
    private static final RenderType SKIN=layer("storage_gel"), EDGE=layer("tint");
    private static RenderType layer(String name) {
        return GlassLayer.make(ResourceLocation.fromNamespaceAndPath("storagegel","textures/block/"+name+".png"));
    }
    // The shell must not occlude the item renderer's later solid pass.
    private abstract static class GlassLayer extends RenderType {
        private GlassLayer() { super("gel",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,1536,false,true,()->{},()->{}); }
        static RenderType make(ResourceLocation skin) {
            return create("storagegel_shell",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,1536,false,true,
                CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new TextureStateShard(skin,false,false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setWriteMaskState(COLOR_WRITE)
                    .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).setCullState(NO_CULL)
                    .createCompositeState(false));
        }
    }
    private static final float[][] POINTS={{0,0,0},{-.22f,.17f,.12f},{.2f,-.17f,-.16f},{.18f,.21f,.2f},
        {-.2f,-.2f,.23f},{.18f,.04f,-.26f},{-.2f,-.1f,-.24f}};
    private static final int N=32;
    private static final float[] X=new float[N+1],Y=new float[N+1],R=new float[N+1];
    static {
        for(int i=0;i<=N;i++) {
            float a=Mth.TWO_PI*i/N;
            X[i]=Mth.cos(a); Y[i]=Mth.sin(a);
            R[i]=.5f/Math.max(Math.abs(X[i]),Math.abs(Y[i]));
        }
    }
    @Override public void render(GelEntity gel,float partial,PoseStack pose,MultiBufferSource buffer,int light,int overlay) {
        if(gel.getLevel()==null) return;
        long tick=gel.getLevel().getGameTime();
        float t=tick%24000+partial;
        float age=Mth.clamp((tick-gel.transition+partial)/8f,0,1);
        float flex=age*age*(3-2*age);
        boolean alert=gel.flashUntil>tick;
        pose.pushPose();
        pose.translate(.5,.5,.5);
        for(int i=0;i<gel.display.size();i++) {
            float[] p=POINTS[i];
            float bob=Mth.sin(t*.23f+i)*(gel.windUntil>tick?.038f:.006f);
            pose.pushPose();
            pose.translate(p[0],p[1]+bob,p[2]);
            pose.mulPose(Axis.YP.rotation(t*.019f+i*1.97f));
            pose.mulPose(Axis.ZP.rotation(bob*2));
            float scale=gel.display.size()==1?.65f:.39f;
            pose.scale(scale,scale,scale);
            Minecraft.getInstance().getItemRenderer().renderStatic(gel.display.get(i),ItemDisplayContext.FIXED,
                light,OverlayTexture.NO_OVERLAY,pose,buffer,gel.getLevel(),i);
            pose.popPose();
        }
        for(Direction side:Direction.values()) {
            float open=side==gel.outlet()?flex:side==gel.previous?1-flex:0;
            pose.pushPose();
            pose.mulPose(new Quaternionf().rotationTo(0,0,1,side.getStepX(),side.getStepY(),side.getStepZ()));
            var mat=pose.last();
            VertexConsumer v=buffer.getBuffer(SKIN);
            int tint=alert?0xffff3632:0xffffffff;
            if(open<.001f) quad(v,mat,4,12,20,28,tint,light);
            else {
                float r=.468f*open;
                float ripple=.006f+.10f*(1-age);
                for(int i=0;i<N;i++) {
                    float ra=radius(r,t,i,ripple), rb=radius(r,t,i+1,ripple);
                    vertex(v,mat,i,R[i],.499f,tint,light);
                    vertex(v,mat,i+1,R[i+1],.499f,tint,light);
                    vertex(v,mat,i+1,rb,.499f,tint,light);
                    vertex(v,mat,i,ra,.499f,tint,light);
                }
                v=buffer.getBuffer(EDGE);
                for(int i=0;i<N;i++) {
                    float a=radius(r,t,i,ripple), b=radius(r,t,i+1,ripple);
                    int glint=alert?0xffff4030:i>4&&i<14?0xffffdb87:0xffd78630;
                    strip(v,mat,i,a,b,1,.499f,.936f,.509f,glint,light);
                    strip(v,mat,i,a,b,.936f,.509f,.885f,.469f,alert?0xffff3024:0xf5a34f16,light);
                    strip(v,mat,i,a,b,.885f,.469f,.83f,.265f,alert?0xb5ff3322:0xb5833c10,light);
                }
            }
            pose.popPose();
        }
        pose.popPose();
    }
    private static float radius(float base,float t,int i,float amplitude) {
        return Math.min(.486f,base*(1+amplitude*Mth.sin(3*i*Mth.TWO_PI/N+t*.17f)));
    }
    private static void quad(VertexConsumer v, PoseStack.Pose m,int a,int b,int c,int d,int color,int light) {
        vertex(v,m,a,R[a],.499f,color,light); vertex(v,m,b,R[b],.499f,color,light);
        vertex(v,m,c,R[c],.499f,color,light); vertex(v,m,d,R[d],.499f,color,light);
    }
    private static void strip(VertexConsumer v, PoseStack.Pose m,int i,float a,float b,float from,float z1,float to,float z2,int color,int light) {
        vertex(v,m,i,a*from,z1,color,light); vertex(v,m,i+1,b*from,z1,color,light);
        vertex(v,m,i+1,b*to,z2,color,light); vertex(v,m,i,a*to,z2,color,light);
    }
    private static void vertex(VertexConsumer v,PoseStack.Pose m,int i,float radius,float z,int color,int light) {
        float x=X[i]*radius,y=Y[i]*radius;
        v.addVertex(m.pose(),x,y,z).setColor(color).setUv(Mth.clamp(x+.5f,0,1),Mth.clamp(.5f-y,0,1))
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,0,1);
    }
}
