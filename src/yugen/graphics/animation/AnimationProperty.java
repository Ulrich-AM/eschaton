package yugen.graphics.animation;

public enum AnimationProperty{
    x(0f), y(0f), rotation(0f), scaleX(1f), scaleY(1f), opacity(1f), visibility(1f), tintR(1f), tintG(1f), tintB(1f), textureBlend(0f);

    public final float defaultValue;

    AnimationProperty(float defaultValue){
        this.defaultValue = defaultValue;
    }

    public void validate(float value){
        if(!Float.isFinite(value)) throw new IllegalArgumentException(name() + " must be finite");
        if((this == scaleX || this == scaleY) && value < 0f){
            throw new IllegalArgumentException(name() + " must be nonnegative");
        }
        if(unitRange() && (value < 0f || value > 1f)){
            throw new IllegalArgumentException(name() + " must be between 0 and 1");
        }
    }

    public boolean unitRange(){
        return this == opacity || this == visibility || this == tintR || this == tintG || this == tintB || this == textureBlend;
    }

    public boolean discrete(){return this == visibility;}

    public float bounded(float value){
        if(!Float.isFinite(value)) throw new IllegalArgumentException(name() + " must be finite");
        if(discrete()) return value >= 0.5f ? 1f : 0f;
        if(unitRange()) return Math.max(0f,Math.min(1f,value));
        if(this == scaleX || this == scaleY) return Math.max(0f,value);
        return value;
    }

    public static AnimationProperty parse(String name){
        for(AnimationProperty property : values()){
            if(property.name().equals(name)) return property;
        }
        throw new IllegalArgumentException("unknown animation property: " + name);
    }
}
