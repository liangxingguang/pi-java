@echo off
setlocal
rem B300 release gate: fixed JDK 25, then delegate to the Bash gate entry point.
set "JAVA_HOME=D:\soft\jdk\jdk-25"
set "MVN=D:\soft\apache-maven-3.9.9\bin\mvn.cmd"
bash "%~dp0release-gate.sh" %*
exit /b %errorlevel%
