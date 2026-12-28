#!/usr/bin/env python3
"""Dry-run by default. Explicit apply is an operator action, never part of app startup."""
import argparse, json, math
from pathlib import Path
PROJECT="shop-ease-228e9"
def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--apply",action="store_true")
    parser.add_argument("--project",default=PROJECT)
    args=parser.parse_args()
    if args.project!=PROJECT:parser.error("This package belongs to "+PROJECT)
    rows=json.loads((Path(__file__).resolve().parents[1]/"firebase/pickup_points.json").read_text())
    ids=set()
    for row in rows:
        assert row["id"] not in ids and "/" not in row["id"]
        ids.add(row["id"])
        assert row["name"].strip() and row["address"].strip()
        assert math.isfinite(row["lat"]) and abs(row["lat"])<=90
        assert math.isfinite(row["lng"]) and abs(row["lng"])<=180
    if not args.apply:
        print(f"DRY RUN: {len(rows)} pickup documents validated; no Firebase connection or writes")
        return
    import firebase_admin
    from firebase_admin import firestore
    app=firebase_admin.initialize_app(options={"projectId":PROJECT})
    db=firestore.client(app)
    existing={d.to_dict().get("name","").strip().casefold() for d in db.collection("pickupPoints").stream()}
    for row in rows:
        ref=db.collection("pickupPoints").document(row["id"])
        if row["name"].casefold() in existing or ref.get().exists:
            print("SKIP existing",row["name"])
            continue
        ref.create({k:v for k,v in row.items() if k!="id"})
        print("CREATED",row["name"])
if __name__=="__main__":main()
