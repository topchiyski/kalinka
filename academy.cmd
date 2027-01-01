@echo off
rem Kalinka: start the course server (academy.cmd, academy.cmd --no-browser), check this clone
rem (academy.cmd --self-test) or make a bundle for a bug report (academy.cmd diagnose,
rem academy.cmd diagnose --grade). Finds Java (JAVA_HOME, then PATH) and checks its version first with
rem one fast JVM call, so an old JDK gets the JDK 25 message at once and never waits for the
rem launcher compile. Then it runs the launcher, tools\launcher\Academy.java, which keeps its own
rem version check as a backstop.
setlocal
pushd "%~dp0"

set "ACADEMY_JAVA="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "ACADEMY_JAVA=%JAVA_HOME%\bin\java.exe"
if not defined ACADEMY_JAVA (
  where java >nul 2>nul && set "ACADEMY_JAVA=java"
)
if not defined ACADEMY_JAVA goto :old_jdk

rem java.specification.version is "25" on JDK 25 and "1.8" on JDK 8; the part before the first dot
rem is the major version, so "1" counts as older than 25. If the value cannot be read, the launcher
rem decides. %%ACADEMY_JAVA%% is expanded once, by the child cmd, inside quotes, and the outer pair
rem of quotes is the one the child strips, so a path with spaces, parentheses, ^ or & works.
set "ACADEMY_JAVA_SPEC="
set "ACADEMY_JAVA_MAJOR="
set "ACADEMY_NOT_DIGIT="
for /f "tokens=1,2 delims== " %%a in ('""%%ACADEMY_JAVA%%" -XshowSettings:properties -version 2>&1"') do if "%%a"=="java.specification.version" if not defined ACADEMY_JAVA_SPEC set "ACADEMY_JAVA_SPEC=%%b"
if not defined ACADEMY_JAVA_SPEC goto :run
for /f "tokens=1 delims=." %%m in ("%ACADEMY_JAVA_SPEC%") do set "ACADEMY_JAVA_MAJOR=%%m"
if not defined ACADEMY_JAVA_MAJOR goto :run
for /f "delims=0123456789" %%d in ("%ACADEMY_JAVA_MAJOR%") do set "ACADEMY_NOT_DIGIT=%%d"
if defined ACADEMY_NOT_DIGIT goto :run
if %ACADEMY_JAVA_MAJOR% LSS 25 goto :old_jdk

:run
"%ACADEMY_JAVA%" tools\launcher\Academy.java %*
set "ACADEMY_EXIT=%ERRORLEVEL%"
popd
exit /b %ACADEMY_EXIT%

:old_jdk
echo Kalinka needs JDK 25. In IntelliJ: File ^> Project Structure ^> SDK ^> Download JDK, version 25. Then run this command again.
popd
exit /b 3
