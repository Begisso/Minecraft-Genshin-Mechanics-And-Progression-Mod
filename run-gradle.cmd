@echo off
setlocal
for /d %%D in ("%~dp0.toolchain\jdk-21*") do (
    set "JAVA_HOME=%%D"
    set "PATH=%%D\bin;%PATH%"
)
call "%~dp0gradlew.bat" %*
exit /b %ERRORLEVEL%
