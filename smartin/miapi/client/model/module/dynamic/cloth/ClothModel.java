package smartin.miapi.client.model.module.dynamic.cloth;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A mutable model representing cloth properties.
 * <p>
 * This class provides a Mojang {@link Codec} for serialization and deserialization
 * of its state. It is deliberately mutable to allow runtime changes without
 * recreating instances.
 */
public class ClothModel {
    private String material;
    private int weight;
    private boolean waterproof;

    /**
     * Creates a new {@code ClothModel} with the specified values.
     */
    public ClothModel(String material, int weight, boolean waterproof) {
        this.material = material;
        this.weight = weight;
        this.waterproof = waterproof;
    }

    // Getters
    public String getMaterial() {
        return material;
    }

    public int getWeight() {
        return weight;
    }

    public boolean isWaterproof() {
        return waterproof;
    }

    // Setters
    public void setMaterial(String material) {
        this.material = material;
    }

    public void setWeight(int weight) {
        this.weight = weight;
    }

    public void setWaterproof(boolean waterproof) {
        this.waterproof = waterproof;
    }

    /**
     * Codec used for encoding and decoding {@link ClothModel} instances.
     */
    public static final Codec<ClothModel> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(
            Codec.STRING.fieldOf("material").forGetter(ClothModel::getMaterial),
            Codec.INT.fieldOf("weight").forGetter(ClothModel::getWeight),
            Codec.BOOL.fieldOf("waterproof").forGetter(ClothModel::isWaterproof)
        ).apply(instance, ClothModel::new)
    );

    @Override
    public String toString() {
        return "ClothModel{" +
            "material='" + material + '\'' +
            ", weight=" + weight +
            ", waterproof=" + waterproof +
            '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ClothModel)) return false;
        ClothModel that = (ClothModel) o;
        return weight == that.weight && waterproof == that.waterproof && java.util.Objects.equals(material, that.material);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(material, weight, waterproof);
    }
}
