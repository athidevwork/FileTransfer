# FileTransfer

WatchService (1)
 ├── subdir-1
 ├── subdir-2
 ├── ...
 └── subdir-1200

Application
 └── WatchService (1)
     ├── Directory A
     ├── Directory B
     └── Directory C

	•	1 WatchService per application
	•	1 registered watch per directory
	•	1–2 threads handling events


cat /proc/sys/fs/inotify/max_user_watches

sudo sysctl -w fs.inotify.max_user_watches=262144

echo "fs.inotify.max_user_watches=262144" | sudo tee -a /etc/sysctl.conf

REST APIs
├── WatcherControlController
├── DirectoryConfigController
└── AuditController

Services
├── WatcherManager (start/stop)
├── DirectoryRegistry (dynamic dirs)
├── FileEventProcessor (async)
└── AuditService

Infra
├── Java NIO WatchService (1 instance)
├── BlockingQueue<Path>
└── ThreadPoolExecutor




### To run the application with the local profile:
 mvn clean spring-boot:run -Dspring.profiles.active=local


