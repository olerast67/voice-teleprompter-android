"""Handle a contributor's request to take an issue. Run only from the trusted default branch."""

import json
import os
import subprocess
from datetime import datetime, timedelta, timezone
from itertools import count

LIMIT = 7
WINDOW = timedelta(hours=24)
TASK_LABELS = {"help wanted", "good first issue", "translation"}


def api(path):
    return json.loads(subprocess.check_output(["gh", "api", path]))


def next_slot(repo, user_id, now):
    # Repository events are newest first. The assignment remains in the history even after
    # the issue is closed or returned. Use the account ID so a rename cannot reset the limit.
    seen = set()
    for page in count(1):
        events = api(f"repos/{repo}/issues/events?per_page=100&page={page}")
        for event in events:
            when = datetime.fromisoformat(event["created_at"].replace("Z", "+00:00"))
            if when <= now - WINDOW:
                return None
            if event["event"] != "assigned" or "pull_request" in event["issue"]:
                continue
            if event["assignee"]["id"] != user_id:
                continue
            # In repository events the actor can be the assignee. The assigner is the bot.
            assigner = event.get("assigner") or event.get("actor") or {}
            if assigner.get("login") != "github-actions[bot]":
                continue
            seen.add(event["id"])  # Pages can overlap if new events arrive during a scan.
            if len(seen) >= LIMIT:
                return when + WINDOW
        if len(events) < 100:
            return None


def claim(repo, number, who, user_id):
    # Read after acquiring the workflow's queue slot. The comment payload may be stale.
    issue = api(f"repos/{repo}/issues/{number}")
    if issue["state"] != "open" or "pull_request" in issue:
        return
    labels = {label["name"] for label in issue["labels"]}
    edit = ["gh", "issue", "edit", number, "--repo", repo]
    if not TASK_LABELS.intersection(labels):
        subprocess.run([*edit, "--add-label", "needs reply"], check=True)
        return

    people = issue["assignees"]
    if any(person["id"] == user_id for person in people):
        return
    if people:
        names = ", ".join("@" + person["login"] for person in people)
        message = (f"@{who} this issue is already assigned to {names}. "
                   f"The [Start here](https://github.com/{repo}/issues/39) list has other open tasks.")
    elif retry := next_slot(repo, user_id, datetime.now(timezone.utc)):
        message = (f"@{who} you've claimed {LIMIT} tasks in the past 24 hours. "
                   f"You can ask again from {retry:%Y-%m-%d %H:%M:%S UTC}.")
    else:
        args = [*edit, "--add-assignee", who]
        if "needs reply" in labels:
            args.extend(["--remove-label", "needs reply"])
        subprocess.run(args, check=True)
        message = (f"Assigned to @{who}, thank you! "
                   f"[CONTRIBUTING.md](https://github.com/{repo}/blob/main/CONTRIBUTING.md#your-first-pull-request) "
                   "has the steps. Questions can go right here in the issue. "
                   "If you can't finish it, write that too and the issue goes back to the list.")
    subprocess.run(["gh", "issue", "comment", number, "--repo", repo, "--body", message], check=True)


if __name__ == "__main__":
    claim(os.environ["GH_REPO"], os.environ["ISSUE"], os.environ["WHO"], int(os.environ["WHO_ID"]))
