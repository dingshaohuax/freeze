@echo off
setlocal
pushd "%~dp0" || exit /b 1
if not defined JAVA_HOME (
    for /d %%D in (".local\jdk-21*") do if exist "%%~fD\bin\java.exe" set "JAVA_HOME=%%~fD"
)
if not defined ANDROID_HOME if exist ".local\android-sdk\platforms" set "ANDROID_HOME=%CD%\.local\android-sdk"
call gradlew.bat :check :app:assembleDebug :app:assembleRelease %*
set "result=%errorlevel%"
popd
exit /b %result%
