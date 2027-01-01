"""Connect two local fixtures without exporting anyone's name, address or ticket text."""
import argparse
import datetime as dt
import json
import time
from urllib.parse import quote

import keys
from loopback import Local


def stamp(seconds):
    if type(seconds) is not int:
        raise ValueError("Expected an epoch second")
    return dt.datetime.fromtimestamp(seconds, dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def project(team, detail):
    item = detail["ticket"]
    number = item["ticket_no"]
    if type(number) is not int or item["id"] != f"{team}-{number}":
        raise ValueError("The connector is restricted to the synthetic demo fixtures.")
    activities = []
    for event in detail["messages"]:
        if event["internal"] not in (0, 1):
            raise ValueError("Unsupported visibility")
        activities.append({
            "at": stamp(event["created_at"]),
            "role": event["role"],
            "internal": event["internal"] == 1,
        })
    return {
        "reference": f"{team}:{number}",
        "priority": item["priority"],
        "state": item["status"],
        "openedAt": stamp(item["created_at"]),
        "activities": activities,
    }


def fetch(team, source_port):
    src = Local(source_port)
    if src.call("/api/health") != {"service": "edgedesk", "local": True}:
        raise RuntimeError("EdgeDesk fixture server unavailable.")
    start = src.call("/api/auth/start", {"identity": team + "-admin"})
    authorize = src.target(start["location"])
    if not authorize.startswith("/api/identity/authorize?"):
        raise RuntimeError("Unexpected identity endpoint.")
    callback = src.call(authorize, expected=303)
    if not callback.startswith("/api/auth/callback?"):
        raise RuntimeError("Unexpected callback.")
    if src.call(callback, expected=303) != "/":
        raise RuntimeError("Unexpected return location.")
    actor = src.call("/api/session")["actor"]
    try:
        if actor["role"] != "admin" or actor["org_id"] != team:
            raise RuntimeError("Wrong team or role.")
        tickets = src.call("/api/tickets")["tickets"]
        expected = range(1041 if team == "kite" else 1047, 1049)
        if sorted(item["ticket_no"] for item in tickets) != list(expected):
            raise RuntimeError("Start a fresh EdgeDesk test instance with node scripts/local.mjs test.")
        trimmed = []
        for record in tickets:
            detail = src.call("/api/tickets/" + quote(record["id"], safe=""))
            if record != detail["ticket"]:
                raise RuntimeError("Ticket changed during export. Re-run using an isolated fixture.")
            trimmed.append(project(team, detail))
        return {"asOf": stamp(int(time.time())), "tickets": trimmed}
    finally:
        src.call("/api/session", method="DELETE", headers={"X-CSRF-Token": actor["csrf"]})


def integrate(source_port, service_port):
    tokens = keys.load()
    dst = Local(service_port)
    if dst.call("/api/health") != {"service": "edgedesk-sla", "status": "ok"}:
        raise RuntimeError("Unexpected service on the loopback port")
    evidence = []
    for team in keys.TEAMS:
        request = fetch(team, source_port)
        header = {"Authorization": "Bearer " + tokens[team]}
        route = f"/api/v1/queues/{team}/first-response"
        other = "tide" if team == "kite" else "kite"
        report = dst.call(route, request, headers=header)
        repeat = dst.call(route, request, headers=header)
        dst.call(route, request, headers={"Authorization": "Bearer " + tokens[other]}, expected=401)
        dst.call(route, fetch(other, source_port), headers=header, expected=422)
        if report != repeat or report["organization"] != team:
            raise RuntimeError("Unexpected replay or queue.")
        by_ref = {d["reference"]: d for d in report["decisions"]}
        if set(by_ref) != {t["reference"] for t in request["tickets"]}:
            raise RuntimeError("Mismatched results")
        for ticket in request["tickets"]:
            replies = [e["at"] for e in ticket["activities"] if not e["internal"] and e["role"] in ("admin", "agent")]
            decision = by_ref[ticket["reference"]]
            if decision["firstReplyAt"] != min(replies, default=None):
                raise RuntimeError("Unexpected first public reply")
            if sum(item["seconds"] for item in decision["allocation"]) != decision["targetSeconds"]:
                raise RuntimeError("Allocation does not match the policy")
        evidence.append({
            "organization": team,
            "asOf": request["asOf"],
            "summary": report["summary"],
            "ticket1048": by_ref[team + ":1048"],
            "replayMatched": True,
            "wrongIdentity": 401,
            "foreignReferences": 422,
            "publicRepliesChecked": len(by_ref),
        })
    return evidence


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=int, choices=(6412, 6212), default=6412)
    parser.add_argument("--service", type=int, default=6219)
    args = parser.parse_args()
    try:
        result = integrate(args.source, args.service)
    except (OSError, ValueError, RuntimeError, KeyError) as exc:
        raise SystemExit(f"Connector stopped ({type(exc).__name__}). Check both local servers and fresh fixtures.") from None
    print(json.dumps(result, indent=2))
