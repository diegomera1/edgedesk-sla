"""Read the Maven dependency tree and emit stable public coordinates, excluding the project itself."""
import json
import sys


def coordinates(parent):
    for child in parent.get("children", []):
        yield (child["groupId"] + ":" + child["artifactId"], child["version"], child["scope"])
        yield from coordinates(child)


if __name__ == "__main__":
    matrix = [
        {"name": name, "version": version, "scope": scope}
        for name, version, scope in sorted(set(coordinates(json.load(sys.stdin))))
    ]
    if not matrix:
        raise SystemExit("The Maven graph did not contain dependencies.")
    print(json.dumps(matrix, indent=2))
