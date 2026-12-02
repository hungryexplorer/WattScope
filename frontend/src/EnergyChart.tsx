import { useEffect, useRef } from 'react'
import * as echarts from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'
import { coverageLabel, localTime, type Series, siteDate } from './model'
echarts.use([BarChart, GridComponent, TooltipComponent, SVGRenderer])
export function bucketTitle(start: string, grain: Series['bucket']) {
  const date = siteDate(start)
  return grain === 'HOUR' ? date + ' ' + localTime(start) : grain === 'MONTH' ? date.slice(0, 7) : date
}
export function chartData(series: Series) {
  return series.items.map((b) => b.energyKwh === null ? null : Number(b.energyKwh))
}
export default function EnergyChart({ series }: { series: Series }) {
  const host = useRef<HTMLDivElement>(null)
  useEffect(() => {
    const el = host.current
    if (!el) return
    const chart = echarts.init(el, undefined, { renderer: 'svg' })
    const names = series.items.map((b) => bucketTitle(b.from, series.bucket))
    const values = chartData(series)
    chart.setOption({
      animation: false,
      grid: { left: 45, right: 12, top: 27, bottom: 34 },
      textStyle: { fontFamily: 'DM Sans Variable, sans-serif' },
      tooltip: {
        trigger: 'axis',
        renderMode: 'richText',
        confine: true,
        axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(45,94,80,.06)' } },
        formatter: (params: { dataIndex: number }[]) => {
          const i = params[0]?.dataIndex
          const b = series.items[i]
          return b
            ? names[i] + '\n' + (b.energyKwh ?? '—') + ' kWh · ' + coverageLabel(b) + '\n' +
              b.observedSlots + '/' + b.expectedSlots + ' recorded'
            : ''
        },
      },
      xAxis: {
        type: 'category',
        data: names,
        axisLine: { lineStyle: { color: '#ced8d1' } },
        axisTick: { show: false },
        axisLabel: {
          color: '#53675e',
          margin: 12,
          hideOverlap: true,
          formatter: (value: string) =>
            series.bucket === 'HOUR' ? value.slice(11) : series.bucket === 'MONTH' ? value : value.slice(5),
        },
      },
      yAxis: {
        type: 'value',
        min: 0,
        name: 'kWh',
        nameTextStyle: { color: '#53675e' },
        axisLabel: { color: '#53675e' },
        splitNumber: 4,
        splitLine: { lineStyle: { type: 'dashed', color: '#dce3dc' } },
      },
      series: [{
        type: 'bar',
        name: 'Recorded energy',
        barCategoryGap: '35%',
        barMaxWidth: 48,
        data: values.map((v, i) => ({
          value: v,
          itemStyle: { color: i === values.length - 1 ? '#94c97e' : '#327564', borderRadius: [4, 4, 0, 0] },
        })),
      }],
    })
    const observer = new ResizeObserver(() => chart.resize())
    observer.observe(el)
    return () => {
      observer.disconnect()
      chart.dispose()
    }
  }, [series])
  return (
    <div
      ref={host}
      className='chart'
      role='img'
      aria-label='Bar chart of recorded energy. Exact values and coverage are in the data table.'
    />
  )
}
