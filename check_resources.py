"""SDK-independent Android localization checks. Run with python3 check_resources.py."""
import re
import unittest
from pathlib import Path
from xml.etree import ElementTree

MAIN = Path(__file__).parent / "android/app/src/main"


def strings(directory):
    result = {}
    for path in (MAIN / "res" / directory).glob("*.xml"):
        for entry in ElementTree.parse(path).findall("string"):
            name = entry.attrib["name"]
            if name in result:
                raise ValueError(f"Duplicate resource {name} in {path}")
            result[name] = "".join(entry.itertext()).strip()
    return result


class Resources(unittest.TestCase):
    def test_references(self):
        names = set(strings("values"))
        for source in (MAIN / "java").rglob("*.java"):
            used = set(re.findall(r"(?<!android\.)\bR\.string\.(\w+)", source.read_text()))
            self.assertFalse(used - names, (source, used - names))

    def test_translations(self):
        english, tamil = strings("values"), strings("values-ta")
        self.assertEqual(english.keys(), tamil.keys())
        placeholder = re.compile(r"%(?:\d+\$)?(?:\.\d+)?[sdf%]")
        for name, text in english.items():
            with self.subTest(name=name):
                self.assertTrue(tamil[name])
                self.assertCountEqual(placeholder.findall(text), placeholder.findall(tamil[name]))
        self.assertRegex(tamil["disclaimer"], r"[\u0b80-\u0bff]")
        self.assertEqual(" ".join(english["disclaimer"].split()),
                         "Research prototype only. Not intended to diagnose or exclude glaucoma. "
                         "Consult an ophthalmologist for clinical evaluation.")


if __name__ == "__main__":
    unittest.main()
