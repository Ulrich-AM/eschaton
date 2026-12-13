package yugen.graphics.animation;

public enum AnimationProperty{
    x(0f), y(0f), rotation(0f), scaleX(1f), scaleY(1f), opacity(1f);

    public final float defaultValue;

    AnimationProperty(float defaultValue){
        this.defaultValue = defaultValue;
    }

    public void validate(float value){
        if(!Float.isFinite(value)) throw new IllegalArgumentException(name() + " must be finite");
        if((this == scaleX || this == scaleY) && value < 0f){
            throw new IllegalArgumentException(name() + " must be nonnegative");
        }
        if(this == opacity && (value < 0f || value > 1f)){
            throw new IllegalArgumentException("opacity must be between 0 and 1");
        }
    }

    public static AnimationProperty parse(String name){
        for(AnimationProperty property : values()){
            if(property.name().equals(name)) return property;
        }
        throw new IllegalArgumentException("unknown animation property: " + name);
    }
}
