@echo off
setlocal
set "HERE=%~dp0"
set "JAVA_HOME=%HERE%.toolchain\jdk-21"
set "GRADLE_USER_HOME=%HERE%.gradle-home"
set "PATH=%JAVA_HOME%\bin;%PATH%"
rem Keep Kotlin/Gradle temp inside the project so restricted environments still work.
if not exist "%HERE%.tmp" mkdir "%HERE%.tmp"
call "%HERE%.toolchain\gradle\bin\gradle.bat" --console=plain %*
endlocal
