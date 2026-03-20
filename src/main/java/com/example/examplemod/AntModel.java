package com.example.examplemod;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

public class AntModel extends AgeableListModel<Ant> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.tryBuild(ExampleMod.MODID, "ant"), "main");

    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart leftWing;
    private final ModelPart rightWing;

    public AntModel(ModelPart root) {
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.leftWing = root.getChild("left_wing");
        this.rightWing = root.getChild("right_wing");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition part = mesh.getRoot();

        part.addOrReplaceChild("head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -3.0F, -3.0F, 6, 6, 6),
            PartPose.offset(0.0F, 20.0F, 0.0F)
        );

        part.addOrReplaceChild("body",
            CubeListBuilder.create().texOffs(0, 12).addBox(-4.0F, -3.0F, -6.0F, 8, 6, 10),
            PartPose.offset(0.0F, 20.0F, 0.0F)
        );

        part.addOrReplaceChild("left_wing",
            CubeListBuilder.create().texOffs(0, 28).addBox(0.0F, 0.0F, -3.0F, 6, 0, 6),
            PartPose.offset(2.0F, 18.0F, -1.0F)
        );

        part.addOrReplaceChild("right_wing",
            CubeListBuilder.create().texOffs(0, 28).addBox(-6.0F, 0.0F, -3.0F, 6, 0, 6),
            PartPose.offset(-2.0F, 18.0F, -1.0F)
        );

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(Ant ant, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * ((float)Math.PI / 180F);
        this.head.xRot = headPitch * ((float)Math.PI / 180F);

        float flap = ageInTicks * 0.6F;
        float wingAmp = ant.isFlapping() ? 1.0F : 0.1F;
        this.leftWing.zRot = (float)Math.sin(flap) * 0.8F * wingAmp;
        this.rightWing.zRot = -(float)Math.sin(flap) * 0.8F * wingAmp;
    }

    @Override
    protected Iterable<ModelPart> headParts() {
        return ImmutableList.of(this.head);
    }

    @Override
    protected Iterable<ModelPart> bodyParts() {
        return ImmutableList.of(this.body, this.leftWing, this.rightWing);
    }
}
