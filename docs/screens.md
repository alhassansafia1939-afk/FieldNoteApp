# Screens

Every screen is a Compose Multiplatform composable in `:ui/commonMain`. Each has empty, loading and
error states where they apply; offline is the normal state for the enumerator app, so it is
explained in place rather than treated as an error.

## Enumerator app (Android; the same code compiles for iOS and desktop)

| Screen | Purpose |
|---|---|
| Pair | Enter your name and scan the laptop's QR code (or type the link) to pair once. |
| Home | Start an interview, resume drafts, see interviews waiting to sync and those already on the laptop. |
| Interview: consent | Read the consent text; agree to start, or decline to record only the refusal. |
| Interview: question | One question per screen with large targets, progress, live validation and inline quality flags. |
| Interview: flag card | Explains a contradiction; "Correct answer" jumps to an involved question, "Confirm as correct" needs a note. |
| Interview: review | Lists anything left to fix, summarises the answers, and finishes the interview. |
| Interview: saved | Confirms the interview is stored on the phone and will go at the next sync. |
| Sync | Pending count, last sync time, "Sync now", progress per batch and clear errors. |

## Researcher app (desktop)

| Screen | Purpose |
|---|---|
| Surveys | List surveys; create one from a template, from scratch, or by describing the study to the AI. |
| Builder | Edit sections, questions, choices, skip logic, constraints and quality rules with live syntax checking, next to a live preview running the phones' interview. |
| Dashboard | Responses against the target, per enumerator and per day, flagged responses with review actions, answer distributions, and CSV export. |
| Team | Pairing QR code, paired phones with last sync and revoke, and the self-fill switch with its QR code. |
| Settings | Network address picker and AI mode, provider, key and time limit. |

## Respondent self-fill (web, served by the laptop)

| Screen | Purpose |
|---|---|
| Survey | The same interview screens in self-fill mode: validation shown, quality flags hidden. |
| Closed | Shown when no survey is open for self-fill. |
| Could not reach | Shown when the laptop cannot be reached; offers to try again. |
| Not sent yet | The answers are kept in the browser and can be sent again. |
| Thank you | The end of the survey. |
