#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use std::env;
use std::fs;
use std::io;
use std::net::{TcpStream, ToSocketAddrs};
#[cfg(windows)]
use std::os::windows::process::CommandExt;
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::sync::Mutex;
use std::thread;
use std::time::{Duration, Instant};

use tauri::{App, Manager, Url, WebviewUrl, WebviewWindowBuilder};

const DEFAULT_PORT: u16 = 8787;

struct Backend {
    child: Mutex<Option<Child>>,
}

impl Backend {
    fn stop(&self) {
        if let Ok(mut guard) = self.child.lock() {
            if let Some(mut child) = guard.take() {
                let _ = child.kill();
                let _ = child.wait();
            }
        }
    }
}

impl Drop for Backend {
    fn drop(&mut self) {
        self.stop();
    }
}

fn main() {
    tauri::Builder::default()
        .setup(|app| {
            let port = env::var("PI_JAVA_WEB_PORT")
                .ok()
                .and_then(|value| value.parse::<u16>().ok())
                .unwrap_or(DEFAULT_PORT);
            let token = env::var("PI_JAVA_WEB_TOKEN").unwrap_or_default();

            let root = backend_root(app)?;
            let java = java_binary(&root);
            let jar = jar_path(&root)?;

            let mut command = Command::new(java);
            command
                .arg("-Dfile.encoding=UTF-8")
                .arg("-jar")
                .arg(jar)
                .arg("--mode")
                .arg("web")
                .arg("--port")
                .arg(port.to_string())
                .stdout(if cfg!(debug_assertions) {
                    Stdio::inherit()
                } else {
                    Stdio::null()
                })
                .stderr(if cfg!(debug_assertions) {
                    Stdio::inherit()
                } else {
                    Stdio::null()
                });
            #[cfg(windows)]
            command.creation_flags(0x0800_0000);
            if !token.is_empty() {
                command.env("PI_JAVA_WEB_TOKEN", &token);
            }
            if let Some(dir) = env::var_os("PI_JAVA_CWD") {
                let dir = PathBuf::from(dir);
                if !dir.is_dir() {
                    return Err(io::Error::new(
                        io::ErrorKind::NotFound,
                        format!("PI_JAVA_CWD is not a directory: {}", dir.display()),
                    )
                    .into());
                }
                command.current_dir(dir);
            }

            let child = command.spawn()?;
            wait_for_http(port)?;
            let token = if token.is_empty() {
                read_gateway_token()?
            } else {
                token
            };
            let url = Url::parse(&format!(
                "http://127.0.0.1:{}/?token={}",
                port,
                encode_query(&token)
            ))?;

            WebviewWindowBuilder::new(app, "main", WebviewUrl::External(url))
                .title("pi-java")
                .build()?;
            app.manage(Backend {
                child: Mutex::new(Some(child)),
            });
            Ok(())
        })
        .build(tauri::generate_context!())
        .expect("failed to build tauri application")
        .run(|app_handle, event| {
            if matches!(&event, tauri::RunEvent::ExitRequested { .. })
                || matches!(&event, tauri::RunEvent::Exit)
            {
                if let Some(backend) = app_handle.try_state::<Backend>() {
                    backend.stop();
                }
            }
        });
}

fn backend_root(app: &App) -> io::Result<PathBuf> {
    if let Some(dir) = env::var_os("PI_JAVA_DIST_DIR") {
        return Ok(PathBuf::from(dir));
    }
    if cfg!(debug_assertions) {
        return Ok(Path::new(env!("CARGO_MANIFEST_DIR"))
            .join("../../pi-java-dist/target/desktop-resources"));
    }
    if let Ok(exe) = env::current_exe() {
        if let Some(dir) = exe.parent() {
            let beside_exe = dir.join("desktop-resources");
            if beside_exe.join("pi-java.jar").is_file() {
                return Ok(beside_exe);
            }
        }
    }
    app.path()
        .resource_dir()
        .map_err(|error| io::Error::new(io::ErrorKind::Other, error.to_string()))
}

fn java_binary(root: &Path) -> PathBuf {
    let name = if cfg!(windows) { "java.exe" } else { "java" };
    let bundled = root.join("jre").join("bin").join(name);
    if bundled.is_file() {
        bundled
    } else {
        PathBuf::from(name)
    }
}

fn jar_path(root: &Path) -> io::Result<PathBuf> {
    let jar = root.join("pi-java.jar");
    if jar.is_file() {
        Ok(jar)
    } else {
        Err(io::Error::new(
            io::ErrorKind::NotFound,
            format!("pi-java.jar not found in {}", root.display()),
        ))
    }
}

fn wait_for_http(port: u16) -> io::Result<()> {
    let address = ("127.0.0.1", port)
        .to_socket_addrs()?
        .next()
        .ok_or_else(|| io::Error::new(io::ErrorKind::Other, "no loopback address"))?;
    let deadline = Instant::now() + Duration::from_secs(20);
    loop {
        if TcpStream::connect(address).is_ok() {
            return Ok(());
        }
        if Instant::now() >= deadline {
            return Err(io::Error::new(
                io::ErrorKind::TimedOut,
                format!("web backend did not start on port {}", port),
            ));
        }
        thread::sleep(Duration::from_millis(200));
    }
}

fn read_gateway_token() -> io::Result<String> {
    let home = env::var_os("USERPROFILE")
        .or_else(|| env::var_os("HOME"))
        .map(PathBuf::from)
        .unwrap_or_default();
    let file = home.join(".pi-java").join("web").join("gateway-token");
    let deadline = Instant::now() + Duration::from_secs(10);
    loop {
        if let Ok(value) = fs::read_to_string(&file) {
            let value = value.trim();
            if !value.is_empty() {
                return Ok(value.to_owned());
            }
        }
        if Instant::now() >= deadline {
            return Err(io::Error::new(
                io::ErrorKind::NotFound,
                format!("gateway token not found at {}", file.display()),
            ));
        }
        thread::sleep(Duration::from_millis(200));
    }
}

fn encode_query(value: &str) -> String {
    let mut encoded = String::new();
    for byte in value.bytes() {
        match byte {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                encoded.push(byte as char);
            }
            _ => encoded.push_str(&format!("%{:02X}", byte)),
        }
    }
    encoded
}
