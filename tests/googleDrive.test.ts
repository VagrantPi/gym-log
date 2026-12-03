import { describe, expect, it } from 'vitest'
import { DRIVE_STATUS_KEY } from '../src/constants'
import { backupFileName, backupsToPrune, driveAvailability, readDriveStatus } from '../src/lib/googleDrive'
import { isSharedOrigin } from '../src/lib/site'
import { DriveAvailability, type DriveFile } from '../src/types'

const store = new Map<string, string>()
globalThis.localStorage = {
  getItem: (k: string) => store.get(k) ?? null,
  setItem: (k: string, v: string) => void store.set(k, v),
  removeItem: (k: string) => void store.delete(k),
  clear: () => store.clear(),
  key: () => null,
  length: 0,
} as Storage

const file = (day: number): DriveFile => ({
  id: `f${day}`,
  name: `b${day}`,
  modifiedTime: `2026-12-${String(day).padStart(2, '0')}T10:00:00.000Z`,
  size: 1,
})

describe('Drive 備份工具', () => {
  it('只保留最新 N 份，不管傳入順序', () => {
    const files = [3, 11, 1, 7, 12, 5, 9, 2, 10, 4, 8, 6].map(file)
    expect(backupsToPrune(files, 10).map((f) => f.id)).toEqual(['f2', 'f1'])
    expect(backupsToPrune(files.slice(0, 5), 10)).toEqual([])
  })

  it('備份檔名含日期與時分', () => {
    expect(backupFileName(new Date(2026, 11, 3, 9, 5))).toBe('gym-log-2026-12-03-0905.json')
  })

  it('備份狀態：正常讀回，壞掉的資料視為沒有', () => {
    store.set(DRIVE_STATUS_KEY, JSON.stringify({ at: 1, ok: true, message: '成功' }))
    expect(readDriveStatus()).toEqual({ at: 1, ok: true, message: '成功' })
    store.set(DRIVE_STATUS_KEY, '{bad')
    expect(readDriveStatus()).toBeNull()
    store.set(DRIVE_STATUS_KEY, JSON.stringify({ at: 'x' }))
    expect(readDriveStatus()).toBeNull()
  })

  it('github.io 底下視為共用來源', () => {
    expect(isSharedOrigin('vagrantpi.github.io')).toBe(true)
    expect(isSharedOrigin('github.io')).toBe(true)
    expect(isSharedOrigin('gym-log.pages.dev')).toBe(false)
    expect(isSharedOrigin('notgithub.io')).toBe(false)
  })

  it('沒有 Client ID 時 Drive 關閉', () => {
    expect(driveAvailability()).toBe(DriveAvailability.NO_CLIENT)
  })
})
