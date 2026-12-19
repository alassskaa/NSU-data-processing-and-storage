package xml1;

import javax.xml.stream.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import xml1.Person.Relation;

final class PeopleWriter {
    static void write(Path file, Collection<Person> people) throws IOException, XMLStreamException {
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(file))) {
            XMLStreamWriter xml = XMLOutputFactory.newFactory().createXMLStreamWriter(out, "UTF-8");
            try {
                xml.writeStartDocument("UTF-8", "1.0");
                xml.writeCharacters("\n");
                xml.writeStartElement("people");
                xml.writeAttribute("count", Integer.toString(people.size()));
                for (Person p : people) writePerson(xml, p);
                xml.writeCharacters("\n");
                xml.writeEndElement();
                xml.writeCharacters("\n");
                xml.writeEndDocument();
                xml.flush();
            } finally {
                xml.close();
            }
        }
    }

    private static void writePerson(XMLStreamWriter xml, Person p) throws XMLStreamException {
        xml.writeCharacters("\n  ");
        xml.writeStartElement("person");
        xml.writeAttribute("id", p.id);
        xml.writeAttribute("gender", p.gender);
        xml.writeCharacters("\n    ");
        xml.writeEmptyElement("name");
        xml.writeAttribute("first", p.first);
        xml.writeAttribute("last", p.last);
        for (Relation r : Relation.values()) {
            Set<Person> relatives = p.relatives.get(r);
            if (r == Relation.SPOUSE) {
                for (Person spouse : relatives) reference(xml, r, spouse, "\n    ");
                continue;
            }
            String group = switch (r) {
                case PARENT -> "parents";
                case CHILD -> "children";
                default -> "siblings";
            };
            xml.writeCharacters("\n    ");
            if (relatives.isEmpty()) xml.writeEmptyElement(group);
            else xml.writeStartElement(group);
            xml.writeAttribute("count", Integer.toString(relatives.size()));
            if (!relatives.isEmpty()) {
                for (Person relative : relatives) reference(xml, r, relative, "\n      ");
                xml.writeCharacters("\n    ");
                xml.writeEndElement();
            }
        }
        xml.writeCharacters("\n  ");
        xml.writeEndElement();
    }

    private static void reference(XMLStreamWriter xml, Relation r, Person person, String indent)
            throws XMLStreamException {
        xml.writeCharacters(indent);
        xml.writeEmptyElement(r.tag(person.gender));
        xml.writeAttribute("ref", person.id);
    }
}
