package xml1;

import java.util.*;
import xml1.PeopleReader.*;
import xml1.Person.Relation;
import static xml1.Person.Relation.*;

final class Registry {
    final Map<String, Person> people = new TreeMap<>();
    private final Map<String, List<Person>> names = new HashMap<>();
    private final Map<String, List<Person>> anchors = new HashMap<>();
    private final List<Entry> withoutId = new ArrayList<>();
    private final List<Link> links = new ArrayList<>();

    void add(Entry entry) {
        if (entry.id() == null) {
            withoutId.add(entry);
            return;
        }
        Person person = people.computeIfAbsent(entry.id(), Person::new);
        if (entry.name() != null) index(anchors, entry.name(), person);
        apply(person, entry.facts());
    }

    private static void index(Map<String, List<Person>> map, String name, Person person) {
        List<Person> matches = map.computeIfAbsent(name, key -> new ArrayList<>());
        if (!matches.contains(person)) matches.add(person);
    }

    void resolve(String count) {
        if (count != null) Person.merge(Integer.parseInt(count), people.size(), "people count");
        for (Person p : people.values()) index(names, p.first + " " + p.last, p);

        List<Entry> ambiguous = new ArrayList<>();
        for (Entry entry : withoutId) {
            List<Person> matches = owners(entry);
            if (matches.size() == 1) apply(matches.get(0), entry.facts());
            else ambiguous.add(entry);
        }
        withoutId.clear();
        boolean progress;
        do {
            progress = links.removeIf(this::connect);
            progress |= ambiguous.removeIf(this::assign);
        } while (progress);
        if (!ambiguous.isEmpty()) throw new IllegalArgumentException("Не определён ID: " + ambiguous.get(0));
        if (!links.isEmpty()) throw new IllegalArgumentException("Не определён родственник: " + links.get(0));
        for (Person p : people.values()) p.validate();
    }

    private List<Person> owners(Entry entry) {
        return anchors.getOrDefault(entry.name(), names.getOrDefault(entry.name(), List.of()));
    }

    private void apply(Person p, List<Fact> facts) {
        for (Fact fact : facts) {
            String v = fact.value();
            String field = p.id + " " + fact.tag();
            switch (fact.tag()) {
                case "first" -> p.first = Person.merge(p.first, v, field);
                case "family" -> p.last = Person.merge(p.last, v, field);
                case "gender" -> p.setGender(gender(v));
                case "children-number" -> p.children = Person.merge(p.children, Integer.valueOf(v), field);
                case "siblings-number" -> p.siblings = Person.merge(p.siblings, Integer.valueOf(v), field);
                case "spouce", "spouse" -> {
                    if (v.equals("NONE")) p.single = true;
                    else links.add(new Link(p, fact));
                }
                default -> links.add(new Link(p, fact));
            }
        }
    }

    private static String gender(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "m", "male" -> "male";
            case "f", "female" -> "female";
            default -> throw new IllegalArgumentException("Неизвестный пол: " + value);
        };
    }

    private record Link(Person from, Relation role, String target, String sex) {
        Link(Person from, Fact fact) {
            this(from, switch (fact.tag()) {
                case "parent", "father", "mother" -> PARENT;
                case "child", "son", "daughter" -> CHILD;
                case "sibling", "brother", "sister" -> SIBLING;
                case "spouce", "spouse", "wife", "husband" -> SPOUSE;
                default -> throw new IllegalArgumentException("Неизвестный тег: " + fact.tag());
            }, fact.value(), switch (fact.tag()) {
                case "father", "son", "brother", "husband" -> "male";
                case "mother", "daughter", "sister", "wife" -> "female";
                default -> null;
            });
        }

        boolean possible(Person to) {
            return (sex == null || to.gender == null || sex.equals(to.gender))
                    && from.accepts(role, to) && to.accepts(role.inverse(), from);
        }

        boolean supported(Person to) {
            return from.relatives.get(role).contains(to) || (role == SPOUSE &&
                    !Collections.disjoint(from.relatives.get(CHILD), to.relatives.get(CHILD)));
        }

        public String toString() { return from.id + " " + role + " " + target; }
    }

    private List<Person> targets(Link link) {
        Person byId = people.get(link.target);
        if (byId != null) return List.of(byId);
        return names.getOrDefault(link.target, List.of());
    }

    private boolean connect(Link link) {
        List<Person> matches = targets(link);
        if (matches.size() > 1) {
            matches = matches.stream().filter(link::possible).toList();
            if (matches.size() > 1) matches = matches.stream().filter(link::supported).toList();
        }
        if (matches.size() != 1) return false;
        Person to = matches.get(0);
        if (to == link.from) throw new IllegalArgumentException("Ссылка на себя: " + link);
        if (link.sex != null) to.setGender(link.sex);
        link.from.relatives.get(link.role).add(to);
        to.relatives.get(link.role.inverse()).add(link.from);
        return true;
    }

    private boolean assign(Entry entry) {
        List<Person> matches = owners(entry).stream().filter(p -> fits(p, entry)).toList();
        if (matches.size() > 1) {
            if (matches.stream().allMatch(p -> known(p, entry))) return true;
            matches = matches.stream().filter(p -> supported(p, entry)).toList();
        }
        if (matches.size() != 1) return false;
        apply(matches.get(0), entry.facts());
        return true;
    }

    private boolean fits(Person p, Entry entry) {
        for (Fact f : entry.facts()) {
            String v = f.value();
            boolean ok = switch (f.tag()) {
                case "first", "family" -> true;
                case "gender" -> p.gender == null || p.gender.equals(gender(v));
                case "children-number" -> countFits(p, CHILD, p.children, v);
                case "siblings-number" -> countFits(p, SIBLING, p.siblings, v);
                default -> {
                    if (v.equals("NONE")) yield p.relatives.get(SPOUSE).isEmpty();
                    Link link = new Link(p, f);
                    yield targets(link).stream().anyMatch(link::possible);
                }
            };
            if (!ok) return false;
        }
        return true;
    }

    private boolean countFits(Person p, Relation role, Integer count, String value) {
        int n = Integer.parseInt(value);
        return (count == null || count == n) && p.relatives.get(role).size() <= n;
    }

    private boolean known(Person p, Entry entry) {
        return entry.facts().stream().allMatch(f -> switch (f.tag()) {
            case "first", "family" -> true;
            case "gender" -> p.gender != null;
            case "children-number" -> p.children != null || p.relatives.get(CHILD).size() == Integer.parseInt(f.value());
            case "siblings-number" -> p.siblings != null || p.relatives.get(SIBLING).size() == Integer.parseInt(f.value());
            default -> false;
        });
    }

    private boolean supported(Person p, Entry entry) {
        for (Fact f : entry.facts()) {
            switch (f.tag()) {
                case "first", "family", "gender", "children-number", "siblings-number" -> {}
                default -> {
                    Link link = new Link(p, f);
                    if (targets(link).stream().anyMatch(link::supported)) return true;
                }
            }
        }
        return false;
    }
}
