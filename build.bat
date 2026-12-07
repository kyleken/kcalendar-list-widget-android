@echo off
rem Builds the release APK on Windows with no setup beyond Android Studio.
rem Gradle 8.11 can't run on Java 25 (Android Studio's newest JBR), so this prefers a JDK 17 or 21.
rem Output: app\build\outputs\apk\release\app-release.apk   Log: build-log.txt (ends with EXIT=0 on success)
cd /d "%~dp0"
set "JAVA_HOME="
for /d %%D in ("%USERPROFILE%\.jdks\*17*" "%USERPROFILE%\.jdks\*21*") do if exist "%%D\bin\java.exe" set "JAVA_HOME=%%D"
if not defined JAVA_HOME if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
echo JAVA_HOME=%JAVA_HOME% > build-log.txt
echo Building Kcalendar Lists... this window closes when done.
call gradlew.bat --no-daemon assembleRelease >> build-log.txt 2>&1
echo EXIT=%ERRORLEVEL% >> build-log.txt
