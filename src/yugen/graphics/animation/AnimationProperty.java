package yugen.graphics.animation;

public enum AnimationProperty{
    x(0f), y(0f), z(0f),
    rotationX(0f), rotationY(0f), rotationZ(0f),
    scaleX(1f), scaleY(1f), scaleZ(1f),
    opacity(1f);

    public final float initial;

    AnimationProperty(float initial){
        this.initial = initial;
    }
}
