package xml1;

import javax.xml.stream.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

final class PeopleReader {
    record Fact(String tag, String value) {}
    record Entry(String id, String name, List<Fact> facts) {}

    static Registry read(Path path) throws IOException, XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        try (InputStream input = Files.newInputStream(path)) {
            XMLStreamReader xml = factory.createXMLStreamReader(input);
            try {
                xml.nextTag();
                xml.require(XMLStreamConstants.START_ELEMENT, null, "people");
                String count = xml.getAttributeValue(null, "count");
                Registry registry = new Registry();
                while (xml.nextTag() == XMLStreamConstants.START_ELEMENT) {
                    xml.require(XMLStreamConstants.START_ELEMENT, null, "person");
                    registry.add(readPerson(xml));
                }
                while (xml.hasNext()) xml.next();
                registry.resolve(count);
                return registry;
            } finally {
                xml.close();
            }
        }
    }

    private static Entry readPerson(XMLStreamReader xml) throws XMLStreamException {
        String id = attribute(xml, "id");
        String name = attribute(xml, "name");
        List<Fact> facts = new ArrayList<>();
        String first = null, last = null;
        if (name != null) {
            String[] parts = name.split(" ", 2);
            if (parts.length != 2) throw new IllegalArgumentException("Неполное ФИО: " + name);
            first = parts[0];
            last = parts[1];
        }
        while (xml.hasNext()) {
            int event = xml.nextTag();
            String tag = xml.getLocalName();
            if (event == XMLStreamConstants.END_ELEMENT) {
                if (tag.equals("person")) break;
                continue;
            }
            if (tag.equals("children") || tag.equals("fullname")) continue;
            if (tag.equals("siblings")) {
                String ids = attribute(xml, "val");
                if (ids != null && !ids.isEmpty()) {
                    for (String sibling : ids.split(" ")) facts.add(new Fact("sibling", sibling));
                }
                continue;
            }
            String value = attribute(xml, "value");
            if (value == null) value = attribute(xml, "id");
            String text = xml.getElementText();
            if (value == null) value = clean(text);
            if (value.isEmpty() || value.equals("UNKNOWN")) continue;
            switch (tag) {
                case "id" -> id = Person.merge(id, value, "id");
                case "first", "firstname" -> first = Person.merge(first, value, "first");
                case "family", "family-name", "surname" -> last = Person.merge(last, value, "family");
                default -> facts.add(new Fact(tag, value));
            }
        }
        if (first != null) facts.add(new Fact("first", first));
        if (last != null) facts.add(new Fact("family", last));
        if (first != null && last != null) name = first + " " + last;
        if (id == null && name == null) throw new XMLStreamException("Нет ID и полного имени", xml.getLocation());
        return new Entry(id, name, facts);
    }

    private static String attribute(XMLStreamReader xml, String key) {
        String value = xml.getAttributeValue(null, key);
        return value == null ? null : clean(value);
    }

    private static String clean(String value) {
        return value.trim().replaceAll("\\s+", " ");
    }
}
