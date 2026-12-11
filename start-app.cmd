@echo off
rem Starts Midnight Munchies. Double-click this file, or run .\start-app.cmd in the terminal.
rem Anything that is already running is left alone.
setlocal
set "APP=%~dp0."

netstat -ano | findstr /R /C:":8080 .*LISTENING" >nul
if errorlevel 1 goto startbackend
echo Backend is already running on port 8080.
goto frontend
:startbackend
echo Starting the backend in a new window...
start "Midnight Munchies backend" /D "%APP%\backend" cmd /k .\mvnw.cmd spring-boot:run

:frontend
netstat -ano | findstr /R /C:":5173 .*LISTENING" >nul
if errorlevel 1 goto startfrontend
echo Frontend is already running. Open http://localhost:5173
goto done
:startfrontend
netstat -ano | findstr /R /C:":5174 .*LISTENING" >nul
if errorlevel 1 goto launchfrontend
echo Something is running on port 5174, probably an older copy of the frontend. Logins do not work there.
echo Press Ctrl+C in the terminal running it, then run this script again.
goto done
:launchfrontend
echo Starting the frontend in a new window...
if exist "%APP%\frontend\node_modules" goto runfrontend
start "Midnight Munchies frontend" /D "%APP%\frontend" cmd /k "npm ci && npm run dev"
goto opened
:runfrontend
start "Midnight Munchies frontend" /D "%APP%\frontend" cmd /k npm run dev
:opened
echo Wait for "Started BackendApplication" in the backend window, then open http://localhost:5173
:done
endlocal
