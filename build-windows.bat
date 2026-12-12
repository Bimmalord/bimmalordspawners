@echo off
setlocal
set "GRADLE=%USERPROFILE%\Downloads\gradle-9.9.3-bin\gradle-9.9.3\bin\gradle.bat"
echo Bimmalord Spawner Stacker - build
echo Java version:
java -version
echo.
if exist "%GRADLE%" (
  call "%GRADLE%" clean build --console=plain
) else (
  call gradle.bat clean build --console=plain
)
set "BUILD_EXIT_CODE=%ERRORLEVEL%"
echo.
if "%BUILD_EXIT_CODE%"=="0" (
  echo BUILD SUCCESSFUL
  echo JAR location: build\libs\BimmalordSpawners-26.4.7.jar
) else (
  echo BUILD FAILED - exit code %BUILD_EXIT_CODE%
)
echo.
pause
exit /b %BUILD_EXIT_CODE%
