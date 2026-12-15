import { BriefcaseIcon, ChartBarIcon, CakeIcon, ShoppingBagIcon, BoltIcon, HeartIcon, TagIcon } from '@heroicons/vue/24/outline';

const icons: Record<string, typeof TagIcon> = {
  briefcase: BriefcaseIcon, 'chart-bar': ChartBarIcon, cake: CakeIcon,
  'shopping-bag': ShoppingBagIcon, bolt: BoltIcon, heart: HeartIcon,
};

export function categoryIcon(name?: string) {
  return name && Object.hasOwn(icons, name) ? icons[name] : TagIcon;
}
