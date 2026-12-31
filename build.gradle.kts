// 顶层构建脚本：便捷构建任务。

tasks.register("assembleDebug") {
    group = "build"
    description = "编译调试版"
    dependsOn(":app:assembleDebug")
}

tasks.register("assembleRelease") {
    group = "build"
    description = "编译发布版"
    dependsOn(":app:assembleRelease")
}
