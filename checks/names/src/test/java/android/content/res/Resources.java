package android.content.res;

public class Resources {
    public static class NotFoundException extends RuntimeException {}

    public CharSequence label;

    public CharSequence getText(int id) {
        if (id == 0 || label == null) throw new NotFoundException();
        return label;
    }
}
