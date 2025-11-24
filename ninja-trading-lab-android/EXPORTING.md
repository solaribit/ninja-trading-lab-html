# Exporting to the `ninja-trading-lab-android` GitHub repository

Use these steps to push the Android project from this folder to your new GitHub repo named `ninja-trading-lab-android`.

1) **Copy (or move) this folder outside the HTML repo**
   - From this root repo: `cp -a ninja-trading-lab-android ../ninja-trading-lab-android` (so it is no longer a nested folder inside another git repo).
   - Work in that copied directory: `cd ../ninja-trading-lab-android`.

2) **Initialize git** in the copied directory
   ```bash
   git init
   git checkout -b main
   ```

3) **Add the GitHub remote** you already created
   ```bash
   git remote add origin git@github.com:<YOUR_GITHUB_USERNAME>/ninja-trading-lab-android.git
   ```
   > Replace `<YOUR_GITHUB_USERNAME>` with your account. If you prefer HTTPS, use `https://github.com/<YOUR_GITHUB_USERNAME>/ninja-trading-lab-android.git` instead.

4) **Commit and push** the code
   ```bash
   git add .
   git commit -m "Initial commit of native Android app"
   git push -u origin main
   ```

5) **(Optional) Add Gradle wrapper before the push** if you want the repo to include it:
   ```bash
   # inside the project folder
   gradle wrapper --gradle-version 8.2
   git add gradlew gradlew.bat gradle/wrapper/
   git commit -m "Add Gradle wrapper"
   git push
   ```

That’s it—the GitHub repository will now contain the native Android version as its root project.
