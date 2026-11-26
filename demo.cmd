@echo off
setlocal
set "HEADED=true"
if not defined SLOW_MO_MS set "SLOW_MO_MS=800"
call "%~dp0mvnw.cmd" -f "%~dp0pom.xml" test %*
exit /b %errorlevel%
