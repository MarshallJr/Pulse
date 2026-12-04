#!/usr/bin/env python3
"""
Spike Personal API : capture les réponses brutes de Garmin pour vérifier les champs réellement
disponibles pour ta montre, et produire des fixtures de test.

Prérequis :
    python3 -m venv .venv && source .venv/bin/activate
    python -m pip install garmin-connect-personal-api-python
    export GARMIN_PERSONAL_API_KEY='ta-clé'      # ou ~/.config/garmin/connect-personal-api-key

Utilisation :
    python tools/spike/capture.py --days 30

Les fichiers sont écrits dans tools/spike/data/ (ignoré par git : ce sont tes données de santé).
Le script affiche ensuite un résumé des champs trouvés, à comparer avec la section
« Points à vérifier avant de coder » du document d'architecture.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import pathlib
import sys
import time

from garmin_personal_api import GarminPersonalApiClient, PersonalApiAuthenticator, resolve_api_key

DATA_DIR = pathlib.Path(__file__).parent / "data"

# Champs que Pulse lit (voir data/garmin/.../GarminMapper.kt).
EXPECTED_SLEEP_FIELDS = [
    "sleepTimeSeconds", "deepSleepSeconds", "remSleepSeconds", "lightSleepSeconds", "awakeSleepSeconds",
    "sleepStartTimestampGMT", "sleepEndTimestampGMT", "averageSpO2Value", "lowestSpO2Value",
    "averageRespirationValue", "avgSleepStress", "sleepScores",
]
EXPECTED_ROOT_FIELDS = ["restingHeartRate", "avgOvernightHrv", "bodyBatteryChange"]


def save(name: str, payload: object) -> None:
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    (DATA_DIR / f"{name}.json").write_text(json.dumps(payload, indent=2, ensure_ascii=False))


def keys_deep(payload: object, prefix: str = "") -> set[str]:
    found: set[str] = set()
    if isinstance(payload, dict):
        for key, value in payload.items():
            path = f"{prefix}.{key}" if prefix else key
            found.add(path)
            found |= keys_deep(value, path)
    elif isinstance(payload, list) and payload:
        found |= keys_deep(payload[0], prefix + "[]")
    return found


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--days", type=int, default=7, help="Garde une petite valeur : chaque jour coûte 4 requêtes")
    parser.add_argument("--pause", type=float, default=0.5, help="Pause entre deux requêtes (secondes)")
    args = parser.parse_args()

    end = dt.date.today()
    start = end - dt.timedelta(days=args.days - 1)

    with PersonalApiAuthenticator() as authenticator:
        token = authenticator.obtain_token(resolve_api_key())

    nights_with_sleep = 0
    with GarminPersonalApiClient(token.access_token) as client:
        day = start
        while day <= end:
            iso = day.isoformat()
            for name, call in (
                ("dailySleep", lambda: client.get_daily_sleep(iso)),
                ("dailyHeartRate", lambda: client.get_daily_heart_rate(iso)),
                ("hrv", lambda: client.get_daily_hrv(iso)),
                ("spo2", lambda: client.get_daily_spo2(iso)),
            ):
                try:
                    payload = call()
                    save(f"{name}_{iso}", payload)
                    if name == "dailySleep" and payload:
                        nights_with_sleep += 1
                except Exception as error:  # noqa: BLE001 - un spike doit continuer malgré une erreur
                    print(f"  {name} {iso} : {error}", file=sys.stderr)
                time.sleep(args.pause)
            day += dt.timedelta(days=1)

        for name, call in (
            # Endpoints par plage utilisés en priorité par Pulse depuis la v0.2.
            ("sleepSummaries", lambda: client.get_daily_sleep_summaries(start.isoformat(), end.isoformat())),
            ("hrvSummaries", lambda: client.get_daily_hrv_summaries(start.isoformat(), end.isoformat())),
            ("dailySummaries", lambda: client.get_daily_summaries(start.isoformat(), end.isoformat())),
            ("dailyStress", lambda: client.get_daily_stress(start.isoformat(), end.isoformat())),
            ("bodyBattery", lambda: client.get_daily_body_battery(start.isoformat(), end.isoformat())),
        ):
            try:
                save(f"{name}_{start}_{end}", call())
            except Exception as error:  # noqa: BLE001
                print(f"  {name} : {error}", file=sys.stderr)

    print(f"\nRéponses enregistrées dans {DATA_DIR}")
    print(f"Nuits avec un résumé de sommeil : {nights_with_sleep}/{args.days}")

    last_sleep = DATA_DIR / f"dailySleep_{end.isoformat()}.json"
    if not last_sleep.exists():
        last_sleep = DATA_DIR / f"dailySleep_{(end - dt.timedelta(days=1)).isoformat()}.json"
    if last_sleep.exists():
        payload = json.loads(last_sleep.read_text())
        found = keys_deep(payload)
        print(f"\nChamps attendus par Pulse dans {last_sleep.name} :")
        for field in EXPECTED_SLEEP_FIELDS:
            mark = "ok " if any(path.endswith(f"dailySleepDTO.{field}") for path in found) else "ABSENT"
            print(f"  [{mark}] dailySleepDTO.{field}")
        for field in EXPECTED_ROOT_FIELDS:
            print(f"  [{'ok ' if field in found else 'ABSENT'}] {field}")
    print("\nCopie une réponse anonymisée de chaque endpoint dans data/garmin/src/test/resources/ pour les tests.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
