package com.storybox.launcher

/**
 * 标准应用入口 Activity（拥有独立 ComponentName 与 taskAffinity），
 * 彻底与旧版 HOME 桌面任务解耦，确保平时打开听听故事时以标准应用任务
 * 正常展示在系统多任务后台列表中。
 */
class StoriesActivity : MainActivity()
