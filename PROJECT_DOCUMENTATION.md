# 📚 Project Documentation: Combined Streaming System

## 🌟 Overview
This project is an advanced, all-in-one streaming platform designed to handle various forms of media streaming, including live browser-based WebRTC broadcasts, multi-source content aggregation (YouTube/Twitch), and secure multicast portal management. It demonstrates complex real-time media handling, secure access control, and robust back-end architecture.

---

## 🛠️ Technology Stack

### Backend
- **Java 17**: Core programming language.
- **Spring Boot 3.3.2**: Main framework for rapid application development.
- **Spring WebFlux / WebSockets**: Used for non-blocking reactive streams and real-time signaling.
- **Spring Security**: For securing endpoints and handling JWT-based authentication.
- **Spring Data JPA**: For database interactions and ORM.

### Frontend
- **Thymeleaf**: Server-side Java template engine used for rendering dynamic HTML views.
- **Vanilla JavaScript & HTML5**: For browser-based WebRTC implementations and UI logic.
- **WebRTC**: Used for real-time peer-to-peer media streaming.

### Database
- **MySQL 8+**: Primary production database for persistent storage.
- **H2 Database**: In-memory database used for the `dev` profile to allow quick, dependency-free local testing.

### Streaming Infrastructure
- **MediaMTX**: An open-source, ready-to-use media server that acts as a bridge for WebRTC, RTMP, HLS, and other protocols.

### DevOps & Deployment
- **Docker & Docker Compose**: For containerization of the application and required services.
- **Maven**: Dependency management and build tool.

---

## 🧩 Project Modules & Features

The application is split into three main modules that run concurrently within the same Spring Boot context, meticulously separated by routing paths.

### 1. 🔴 Live Broadcast Module (Route: `/` and `/broadcast`)
This module allows users to start a live stream directly from their web browser using WebRTC, and viewers to watch it in real-time with ultra-low latency.

**Key Features:**
- **Browser-based Streaming:** Broadcasters can use their laptop webcam and microphone to start a stream without external software like OBS.
- **WebRTC Signaling:** Uses Spring WebSockets to negotiate connections between the broadcaster and the media server.
- **Auto-generated Viewer Links:** Automatically creates shareable links (`/watch/{streamId}`) for viewers to join the broadcast.

### 2. 📡 Multicast Portal (Route: `/multicast`)
A content management system designed for administrators to manage media assets and for users to consume curated video content.

**Key Features:**
- **Role-Based Access Control (RBAC):** Distinct login portals and dashboards for `Admins` and standard `Users`.
- **JWT Authentication:** Secure stateless authentication for all API interactions.
- **Content Management:** Admins can organize, upload, or link media files.
- **Group APIs:** Infrastructure to support multicast streaming groups.

### 3. 📺 StreamHub Module (Route: `/streamhub`)
An aggregator and dashboard for discovering and watching external live streams (like Twitch and YouTube) categorized by topics.

**Key Features:**
- **Multi-Source Aggregation:** Pulls active live streams from different platforms into one unified interface.
- **Category Dashboard:** Streams are organized by categories (e.g., Gaming, News, Tech) for easy discovery.
- **Embedded Player Views:** Dedicated watch pages (`/streamhub/watch`) that embed external streams cleanly within the application.
- **Isolated User Context:** Features its own login and session management to avoid interfering with the main broadcast app.
