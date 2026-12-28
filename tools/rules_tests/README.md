Run locally in a sandbox Firebase emulator, never in the real ShopEase project.
1. Install Node, Firebase CLI and its Firestore emulator. In a separate terminal start the Firestore emulator with project demo-shopease-store (configure the CLI to use the included firebase.rules). 
2. In this directory: npm install
3. Set FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 (or the emulator's actual port); npm test.
The fixture clears only its demo emulator data and verifies strict creation rules and owner isolation. The tests have not been executed here because Firebase CLI/emulator and npm dependencies are unavailable.
