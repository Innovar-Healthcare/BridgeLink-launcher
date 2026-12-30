#define MyAppName "BridgeLink Administrator Launcher (OMSIC)"
#define MyAppVersion "1.3.1"
#define MyAppPublisher "OMSIC s.r.l."
#define MyAppExeName "BridgeLink-Launcher-OMSIC.exe"

[Setup]
AppId={{7C9E2A41-3B5D-4F68-9A2C-EDP2662BRIDGELINK}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppName} {#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={autopf}\BridgeLink-Launcher-OMSIC
DefaultGroupName=BridgeLink
DisableProgramGroupPage=yes
OutputDir=..\..\dist
OutputBaseFilename=BridgeLink-Launcher-OMSIC-1.3.1-setup
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern
PrivilegesRequired=admin
ArchitecturesInstallIn64BitMode=x64
UninstallDisplayName={#MyAppName} {#MyAppVersion}
UninstallDisplayIcon={app}\{#MyAppExeName}
SetupIconFile=src\main\resources\images\bridgelink.ico

[Languages]
Name: "italian"; MessagesFile: "compiler:Languages\Italian.isl"
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; Flags: unchecked

[Files]
Source: "target\appimage\BridgeLink-Launcher-OMSIC\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\BridgeLink Administrator Launcher"; Filename: "{app}\{#MyAppExeName}"; WorkingDir: "{app}"
Name: "{autodesktop}\BridgeLink Administrator Launcher"; Filename: "{app}\{#MyAppExeName}"; WorkingDir: "{app}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "Avvia BridgeLink Administrator Launcher"; Flags: nowait postinstall skipifsilent
