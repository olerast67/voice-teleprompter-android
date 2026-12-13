#!/usr/bin/env bash
# Keeps assigned tasks from sitting forever with someone who went quiet. For each open issue assigned to someone
# from outside the project, the clock starts at the assignment or at that person's last comment there, whichever
# is later. With no open pull request from them in this repository:
#   - after REMIND_DAYS a comment asks how it is going (once);
#   - after RETURN_DAYS the assignment is removed and the issue goes back to the list.
# DRY_RUN=1 only prints what it would do. Needs GH_TOKEN and GH_REPO.
set -euo pipefail

REMIND_DAYS=${REMIND_DAYS:-7}
RETURN_DAYS=${RETURN_DAYS:-14}
OWNER=${GH_REPO%%/*}
now=$(date -u +%s)
marker="<!-- suflyor-reminder -->"

act() {
  if [ "${DRY_RUN:-0}" = 1 ]; then echo "  would run: $*"; else "$@"; fi
}

gh issue list --repo "$GH_REPO" --state open --limit 300 --json number,assignees \
  --jq '.[] | select(.assignees | length > 0) | "\(.number) \(.assignees | map(.login) | join(","))"' |
while read -r num people; do
  for who in ${people//,/ }; do
    [ "$who" = "$OWNER" ] && continue
    events=$(gh api --paginate "repos/$GH_REPO/issues/$num/timeline?per_page=100" \
      --jq ".[] | select((.event == \"assigned\" and .assignee.login == \"$who\") or (.event == \"commented\" and .user.login == \"$who\")) | .created_at")
    since=$(printf '%s\n' "$events" | sort | tail -n 1)
    [ -n "$since" ] || continue
    days=$(( (now - $(date -u -d "$since" +%s)) / 86400 ))

    open_prs=$(gh api -X GET search/issues -f q="repo:$GH_REPO is:pr is:open author:$who" --jq .total_count)
    echo "#$num @$who: $days days since $since, open pull requests: $open_prs"
    [ "$open_prs" = 0 ] || continue

    reminded=$(gh api --paginate "repos/$GH_REPO/issues/$num/comments?per_page=100&since=$since" \
      --jq "[.[] | select(.body | contains(\"$marker\")) | select(.body | contains(\"@$who\"))] | length" | awk '{ s += $1 } END { print s + 0 }')

    if [ "$days" -ge "$RETURN_DAYS" ] && [ "$reminded" -gt 0 ]; then
      act gh issue edit "$num" --repo "$GH_REPO" --remove-assignee "$who"
      act gh issue comment "$num" --repo "$GH_REPO" --body "@$who I've put this issue back on the list, since there has been no pull request for $RETURN_DAYS days. If you are still on it, write here and it's yours again, and a draft pull request with part of the work is welcome any time. Thank you for picking it up!"
    elif [ "$days" -ge "$REMIND_DAYS" ] && [ "$reminded" = 0 ]; then
      act gh issue comment "$num" --repo "$GH_REPO" --body "$marker
@$who how is it going? If you are stuck, ask right here. A draft pull request with part of the work is welcome too. If you can't do it now, just say so and the issue goes back to the list; without news it goes back by itself in another week."
    fi
  done
done
