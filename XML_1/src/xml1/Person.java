package xml1;
import java.util.*;

final class Person {
    enum Relation {
        PARENT, CHILD, SIBLING, SPOUSE;

        Relation inverse() {
            return switch (this) {
                case PARENT -> CHILD;
                case CHILD -> PARENT;
                default -> this;
            };
        }

        String tag(String gender) {
            boolean male = gender.equals("male");
            return switch (this) {
                case PARENT -> male ? "father" : "mother";
                case CHILD -> male ? "son" : "daughter";
                case SIBLING -> male ? "brother" : "sister";
                case SPOUSE -> male ? "husband" : "wife";
            };
        }
    }

    final String id;
    String first, last, gender;
    Integer children, siblings;
    boolean single;
    final Map<Relation, Set<Person>> relatives = new EnumMap<>(Relation.class);

    Person(String id) {
        this.id = id;
        for (Relation r : Relation.values()) relatives.put(r, new LinkedHashSet<>());
    }

    static <T> T merge(T old, T value, String field) {
        if (old != null && !old.equals(value))
            throw new IllegalArgumentException(field + ": " + old + " / " + value);
        return value;
    }

    void setGender(String value) {
        gender = merge(gender, value, id + " gender");
    }

    boolean accepts(Relation r, Person other) {
        Set<Person> known = relatives.get(r);
        if (other == this) return false;
        if (known.contains(other)) return true;
        return switch (r) {
            case SPOUSE -> !single && known.isEmpty();
            case CHILD -> children == null || known.size() < children;
            case SIBLING -> siblings == null || known.size() < siblings;
            case PARENT -> known.size() < 2;
        };
    }

    void validate() {
        if (first == null || last == null || gender == null)
            throw new IllegalArgumentException(id + ": неполные данные о человеке");
        checkCount(Relation.CHILD, children);
        checkCount(Relation.SIBLING, siblings);
        if (single) checkCount(Relation.SPOUSE, 0);
        if (relatives.get(Relation.SPOUSE).size() > 1 || relatives.get(Relation.PARENT).size() > 2)
            throw new IllegalArgumentException(id + ": слишком много супругов или родителей");
    }

    private void checkCount(Relation r, Integer expected) {
        int actual = relatives.get(r).size();
        if (expected != null && expected != actual)
            throw new IllegalArgumentException(id + " " + r + ": ожидалось " + expected + ", найдено " + actual);
    }
}
