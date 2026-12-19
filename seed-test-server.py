"""Create the account and rooms that the tests expect on an empty test homeserver.

Usage: seed-test-server.py http://127.0.0.1:18008 REGISTRATION_TOKEN
Account: tester, password pw-tester.
"""
import json
import struct
import sys
import urllib.error
import urllib.request
import zlib
from urllib.parse import quote

server, registration_token = sys.argv[1:]


def call(method, path, body=None, token=None, raw=None, kind="application/json"):
    data = raw if raw is not None else None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(server + path, method=method, data=data)
    request.add_header("Content-Type", kind)
    if token:
        request.add_header("Authorization", "Bearer " + token)
    try:
        return json.load(urllib.request.urlopen(request))
    except urllib.error.HTTPError as error:
        reply = json.load(error)
        if "session" in reply:
            return reply
        raise RuntimeError(path, reply)


V3 = "/_matrix/client/v3"


def register(user, name):
    body = {"username": user, "password": "pw-" + user}
    session = call("POST", V3 + "/register", body)["session"]
    body["auth"] = {"type": "m.login.registration_token", "token": registration_token, "session": session}
    reply = call("POST", V3 + "/register", body)
    call("PUT", f"{V3}/profile/{quote(reply['user_id'])}/displayname", {"displayname": name}, reply["access_token"])
    return reply["user_id"], reply["access_token"]


def room(token, **options):
    return call("POST", V3 + "/createRoom", options, token)["room_id"]


def red_png(size):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))
    rows = (b"\0" + b"\xff\0\0" * size) * size
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))


tester, token = register("tester", "Tester")
jose, jose_token = register("jose", "José Álvarez")
cara, cara_token = register("cara", "Cara")

for i in range(230):
    room(token, name=f"Filler {i:03d}")
room(token, name="Parish Council")
room(token, name="Family – Überlingen")
room(token, name="A Space", creation_content={"type": "m.space"})
room(token, room_alias_name="onlyalias")
direct = room(jose_token, is_direct=True, invite=[tester], preset="trusted_private_chat")
group = room(cara_token, invite=[tester, jose], preset="private_chat")
for unnamed in (direct, group):
    call("POST", f"{V3}/join/{quote(unnamed)}", {}, token)
room(cara_token, name="Pending Invite", invite=[tester])
call("POST", f"{V3}/rooms/{quote(room(token, name='Upgraded'))}/upgrade", {"new_version": "12"}, token)
call("POST", f"{V3}/rooms/{quote(room(token, name='Left Room'))}/leave", {}, token)
picture = call("POST", "/_matrix/media/v3/upload", token=token, raw=red_png(300), kind="image/png")["content_uri"]
call("PUT", f"{V3}/rooms/{quote(room(token, name='With Avatar'))}/state/m.room.avatar/", {"url": picture}, token)
