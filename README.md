# 🎥 Omni-Stream-Platform

![Java](https://img.shields.io/badge/java-%23ED8B00.svg?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-F2F4F9?style=for-the-badge&logo=spring-boot)
![MySQL](https://img.shields.io/badge/mysql-%2300f.svg?style=for-the-badge&logo=mysql&logoColor=white)
![Docker](https://img.shields.io/badge/docker-%230db7ed.svg?style=for-the-badge&logo=docker&logoColor=white)

A comprehensive, all-in-one Spring Boot application that unifies multiple streaming and content management workflows into a single powerful platform.

## 💡 About This Project (Portfolio Showcase)

### 📖 Why "Omni-Stream-Platform"?
The name **Omni** (meaning "all" or "everything") reflects the core architecture of this project. Instead of building isolated microservices, this platform serves as an all-encompassing foundation that handles **all** media requirements in one place. It seamlessly merges live WebRTC broadcasting, multicast administrative management, and third-party stream aggregation (Twitch/YouTube) into a single, unified ecosystem.

I built this project to demonstrate my ability to architect and develop complex, real-time multimedia web applications using the **Java Spring Boot** ecosystem. Handling live video streams, concurrent users, and WebRTC signaling requires a deep understanding of network protocols, concurrency, and scalable architecture. 

By unifying three distinct modules (WebRTC Broadcast, Multicast Management, and Stream Aggregation) into a single monolithic codebase, this project showcases my skills in:
- Implementing **Real-time WebSockets & WebRTC** for ultra-low latency video streaming.
- Designing **Role-Based Access Control (RBAC)** and **JWT security**.
- Managing diverse databases (H2 for dev, MySQL for production) and containerizing the stack with **Docker**.
- Structuring clean, maintainable, and separated routing logic in a large application.

## ✨ Features

- **🔴 Live Broadcast Module:** Browser-based WebRTC streaming capability.
- **📡 Multicast Portal:** Admin and user content management with multicast group APIs.
- **📺 StreamHub Module:** Category-based discovery of live YouTube and Twitch streams.

---

## 📂 Folder Structure for GitHub

When uploading this project to GitHub, only the essential source code files and configuration should be committed. The `.gitignore` file is already configured to exclude unnecessary files like build artifacts and IDE configurations.

Here is the professional folder structure you should push to GitHub:

```text
├── .mvn/                  # Maven Wrapper files
├── src/                   # Source code (Java & Resources)
├── .gitignore             # Ignored files for Git
├── docker-compose.yml     # Docker services configuration
├── Dockerfile             # App Dockerfile
├── mediamtx.yml           # MediaMTX configuration
├── mvnw                   # Maven wrapper for Unix
├── mvnw.cmd               # Maven wrapper for Windows
├── pom.xml                # Maven dependencies and build config
├── README.md              # Project documentation (This file)
├── run-app.bat            # Script to run the app
├── start-global.bat       # Script for global network execution
└── start-local.bat        # Script for local network execution
```

*Note: Folders like `target/`, `.idea/`, `.vscode/`, and `.uploads/` are safely ignored by Git and won't be uploaded.*

---

## 🚀 Getting Started

### Prerequisites

- **Java Development Kit (JDK):** Version 17 or newer.
- **Database (Optional):** MySQL 8+ (Only required if you want to use the default database mode instead of the in-memory H2 database).
- **Maven:** (Included via `mvnw` wrapper).

### 🏃 Quick Local Run (Dev Mode)

For the easiest local setup, use the `dev` profile. This starts the application with an in-memory **H2 database**, meaning no MySQL installation is required.

```powershell
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev
```

Once the application is running, you can access the following portals:

- **Live Broadcast Home:** [http://localhost:8080/](http://localhost:8080/)
- **StreamHub Dashboard:** [http://localhost:8080/streamhub/login](http://localhost:8080/streamhub/login)
- **Multicast Portal:** [http://localhost:8080/multicast](http://localhost:8080/multicast)

### 🌍 Global Access Run

To expose the combined application publicly with a single click (using a public HTTPS tunnel), run the global start script:

```powershell
.\start-global.bat
```

This starts the application in `dev` mode and provides you with public URLs:
- **Public Home:** `https://<YOUR_ID>.lhr.life/`
- **Public Broadcast:** `https://<YOUR_ID>.lhr.life/broadcast`
- *(Generated watch links will automatically use the public domain)*

---

## 🗺️ Application Routing

| Module | Route | Description |
| :--- | :--- | :--- |
| **Broadcast** | `/` | Live broadcast landing page |
| | `/broadcast` | Broadcaster streaming studio |
| | `/watch/{streamId}` | Viewer page for WebRTC broadcast |
| **StreamHub** | `/streamhub/login` | StreamHub user login |
| | `/streamhub/dashboard` | StreamHub category dashboard |
| | `/streamhub/watch` | StreamHub embedded watch page |
| **Multicast** | `/multicast` | Multicast portal landing page |
| | `/multicast/admin-login.html`| Admin authentication |
| | `/multicast/user-login.html` | User authentication |

---

## 🔐 Default Credentials

| Role | Username (Email) | Password |
| :--- | :--- | :--- |
| **Admin** | `admin` | `admin123` |
| **StreamHub Demo** | `demo` | `demo123` |
| **Default User 1** | `user1@example.com` | `user123` |
| **Default User 2** | `user2@example.com` | `user123` |
| **Default User 3** | `user3@example.com` | `user123` |

*(Note: In dev mode, `app.seed.userCount` is set to `0` by default in `application-dev.yml`)*

---

## 🗄️ Database Configuration Modes

### 1. Dev Mode (H2 In-Memory)
Starts the application instantly using an ephemeral database.
- **Command:** `.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev`

### 2. Production Mode (MySQL)
Connects to a persistent MySQL instance. Configured via `src/main/resources/application.yml`.
- **Command:** `.\mvnw.cmd spring-boot:run`

---

## 📝 Architectural Notes

- **Separation of Concerns:** The multicast UI is strategically placed under `/multicast/...` to avoid conflicts with the main homepage. Similarly, StreamHub operates under `/streamhub/...`.
- **Public Endpoints:** Live broadcast endpoints and WebSocket signaling remain public.
- **Security:** Admin and multicast management APIs are secured and require JWT authentication.
