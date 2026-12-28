# RepDB

The drawings of the exercises come from [RepDB](https://repdb.co), free version, by way of
[RepDB/exercise-dataset](https://github.com/RepDB/exercise-dataset) at commit
`240f80216db18050f19d9cd8402ca126476d2b96`. Its terms are in `LICENSE-DATA.md` over there.

**Exercise data by RepDB (repdb.co)**

What that means here:

- Showing the drawings inside the app and on the website is allowed, and so is resizing and recoloring them.
- The credit above, with its link, has to be visible. The app has it under the month's plan and in the list of a workout, and the
  website in the footer of every page with a phone.
- The data and the pictures may not be handed out again, converted or not. So they are not in this repository, in its
  screenshots, in the APK or in anything CI uploads. The server's image makes them while it is built, and serves them
  to whoever is signed in. Anybody else only gets the ones that the phones of the website show, from the fixed list
  `SHOWN` in `server/src/website.ts`, with no way to ask for that list. That image must not go to a public registry.
- The pictures may not be fed to generative AI. `server/art/animate.py` only sorts, moves and recolors pixels.
- The animations in `premium-samples` are not used.

`server/catalog/exercises.json` uses RepDB's ids to find the pictures. The names, muscles, limits and tips in it were written for gymmr.
