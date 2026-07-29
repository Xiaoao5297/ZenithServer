package moe.berd.pocket_server.utils;

import android.annotation.*;
import android.content.*;
import android.content.res.*;
import android.os.*;
import android.util.Log;

import java.io.*;
import java.lang.Process;
import java.net.*;
import java.nio.charset.*;
import java.security.cert.*;
import java.util.*;

import javax.net.ssl.*;

import moe.berd.pocket_server.activity.*;
import moe.berd.pocket_server.exception.*;
import moe.berd.pocket_server.fragment.*;

@SuppressWarnings({"ResultOfMethodCallIgnored","UnusedReturnValue","WeakerAccess"})
public class ServerUtils
{
	private static File appDirectory=null, appFilesDirectory=null, phpFile=null;
	private static File nukkitDataDirectory=null, pocketmineDataDirectory=null;
	
	private static volatile Process serverProcess=null;
	private static volatile InputStreamReader stdout=null;
	private static volatile OutputStreamWriter stdin=null;
	
	private static long startTime=0;
	
	@SuppressLint("SdCardPath")
	public static void init(Context ctx)
	{
		appFilesDirectory=ctx.getFilesDir();
		if(appFilesDirectory==null)
		{
			ContextWrapper wrapper=new ContextWrapper(ctx);
			if(wrapper.getApplicationInfo().dataDir!=null)
			{
				appFilesDirectory=new File(wrapper.getApplicationInfo().dataDir,"files");
			}
			else
			{
				appFilesDirectory=new File("/data/user/0/net.fengberd.minecraftpe_server/files/");
			}
		}
		appDirectory=appFilesDirectory.getParentFile();
		File cacheDir=ctx.getCodeCacheDir();
		File cachePhp=new File(cacheDir,"php");
		if(cachePhp.exists() && cachePhp.canExecute())
		{
			phpFile=cachePhp;
		}
		else
		{
			File old=new File(appDirectory,"php");
			phpFile=old.exists() ? old : cachePhp;
		}
	}
	
	public static File getAppDirectory()
	{
		return appDirectory;
	}
	
	public static File getAppFilesDirectory()
	{
		return appFilesDirectory;
	}
	
	public static File getDataDirectory()
	{
		File extDir=Environment.getExternalStorageDirectory();
		if(extDir==null) extDir=new File("/sdcard");
		if(nukkitDataDirectory==null) nukkitDataDirectory=new File(extDir,"Nukkit");
		if(pocketmineDataDirectory==null) pocketmineDataDirectory=new File(extDir,"PocketMine");
		File dir=MainActivity.nukkitMode ? nukkitDataDirectory : pocketmineDataDirectory;
		dir.mkdirs();
		return dir;
	}
	
	public static void killServer()
	{
		try
		{
			ConsoleFragment.logLine("[PocketServer] Killing server...");
			if(serverProcess!=null)
			{
				serverProcess.destroy();
				serverProcess.waitFor();
			}
		}
		catch(Exception e)
		{
			Log.e("PocketServer","killServer failed",e);
		}
	}
	
	public static boolean isRunning()
	{
		try
		{
			if(serverProcess!=null)
			{
				serverProcess.exitValue();
			}
		}
		catch(Exception e)
		{
			return true;
		}
		return false;
	}
	
	@SuppressWarnings("SpellCheckingInspection")
	public static void runServer()
	{
		File f=new File(getDataDirectory(),"tmp");
		if(!f.isDirectory() && f.exists())
		{
			f.delete();
		}
		f.mkdirs();
		setPermission();
		String file=MainActivity.nukkitMode ? "/Nukkit.jar" : (new File(getDataDirectory(),"/PocketMine-MP.phar")
			.exists() ? "/PocketMine-MP.phar" : "/src/pocketmine/PocketMine.php");
		File ini=new File(getDataDirectory() + "/php.ini");
		if(!MainActivity.nukkitMode && !ini.exists())
		{
			try
			{
				ini.createNewFile();
				FileOutputStream os=new FileOutputStream(ini);
				os.write(("zend.enable_gc=On\nzend.assertions=-1\n\nenable_dl=On\nallow_url_fopen=On\nmax_execution_time=0\nregister_argc_argv=On\n\nerror_reporting=-1\ndisplay_errors=stderr\ndisplay_startup_errors=On\n\ndefault_charset=\"UTF-8\"\n\nphar.readonly=Off\nphar.require_hash=On\n\nopcache.enable=1\nopcache.enable_cli=1\nopcache.save_comments=1\nopcache.load_comments=1\nopcache.fast_shutdown=0\nopcache.memory_consumption=128\nopcache.interned_strings_buffer=8\nopcache.max_accelerated_files=4000\nopcache.optimization_level=0xffffffff")
					.getBytes(StandardCharsets.UTF_8));
				os.close();
			}
			catch(Exception ignored)
			{
			
			}
		}
		String[] args;
		if(MainActivity.nukkitMode)
		{
			args=new String[]{
				getAppDirectory() + "/java/jre/bin/java","-Djline.terminal=off","-jar",
				getDataDirectory() + file,MainActivity.ansiMode ? "enable-ansi" : "disable-ansi"
			};
		}
		else
		{
			args=new String[]{
				phpFile.getAbsolutePath(),
				"-c",
				getDataDirectory() + "/php.ini",
				getDataDirectory() + file,
				MainActivity.ansiMode ? "--enable-ansi" : "--disable-ansi",
				"--no-wizard"
			};
		}
		try
		{
			startTime=System.currentTimeMillis();
			ProcessBuilder builder=new ProcessBuilder(args);
			builder.redirectErrorStream(true);
			builder.directory(getDataDirectory());
			builder.environment().put("TMPDIR",getDataDirectory() + "/tmp");
			serverProcess=builder.start();
			stdout=new InputStreamReader(serverProcess.getInputStream(),StandardCharsets.UTF_8);
			stdin=new OutputStreamWriter(serverProcess.getOutputStream(),StandardCharsets.UTF_8);
			Thread tMonitor=new Thread()
			{
				public void run()
				{
					BufferedReader br=new BufferedReader(stdout);
					try
					{
						int size;
						char[] buffer=new char[8192];
						while(isRunning() && (size=br.read(buffer,0,buffer.length))!=-1)
						{
							StringBuilder s=new StringBuilder();
							for(int i=0;i<size;i++)
							{
								char c=buffer[i];
								switch(c)
								{
								case '\r':
									continue;
								case '\n':
									ConsoleFragment.logLine(s.toString());
									s=new StringBuilder();
									break;
								case '\u0007':
									s=new StringBuilder();
									break;
								default:
									s.append(c);
									break;
								}
							}
						}
					}
					catch(IOException ignored)
					{
					
					}
					catch(Exception e)
					{
						e.printStackTrace();
					}
				finally
				{
					try
					{
						br.close();
					}
					catch(Exception e)
					{
						e.printStackTrace();
					}
				}
				boolean crashed=System.currentTimeMillis()-startTime>=3000;
				if(crashed)
				{
					ConsoleFragment.logLine("[PocketServer] Server was stopped.");
				}
				else
				{
					ConsoleFragment.logLine("[PocketServer] Server start failed!");
					MainActivity.postStartFailedWarning();
				}
				boolean autoRestart=ConfigProvider.getBoolean("AutoRestart",true) && !isManualStop && crashed;
				isManualStop=false;
				if(autoRestart)
				{
					ConsoleFragment.logLine("[PocketServer] 10 秒后自动重启...");
					try { Thread.sleep(10000); } catch(Exception ignored){}
					if(isRunning()) return;
					ConsoleFragment.logLine("[PocketServer] 正在自动重启...");
					runServer();
				}
				else
				{
					MainActivity.postStopService();
				}
				}
			};
			tMonitor.start();
		}
		catch(Exception e)
		{
			ConsoleFragment.logLine("[PocketServer] Unable to start " + (MainActivity.nukkitMode ? "Java" : "PHP") + ".");
			ConsoleFragment.logLine(e.toString());
			MainActivity.postStopService();
			killServer();
		}
	}
	
	public static volatile boolean isManualStop=false;

	public static void restartServer()
	{
		new Thread(()->{
			ConsoleFragment.logLine("[PocketServer] 正在重启服务器...");
			writeCommand("stop");
			try { Thread.sleep(2000); } catch(Exception ignored){}
			if(isRunning())
			{
				killServer();
				try { Thread.sleep(1000); } catch(Exception ignored){}
			}
			MainActivity.postStopService();
			try { Thread.sleep(500); } catch(Exception ignored){}
			runServer();
		}).start();
	}

	public static boolean writeCommand(String cmd)
	{
		try
		{
			stdin.write(cmd + "\r\n");
			stdin.flush();
		}
		catch(Exception e)
		{
			return false;
		}
		return true;
	}
	
	public static void walkSetPermission(File folder)
	{
		folder.setReadable(true,true);
		folder.setExecutable(true,true);
		File[] files=folder.listFiles();
		if(files==null)
		{
			return;
		}
		for(File file : files)
		{
			file.setReadable(true,true);
			file.setExecutable(true,true);
			if(file.isDirectory())
			{
				walkSetPermission(file);
			}
		}
	}
	
	public static void setPermission()
	{
		try
		{
			if(MainActivity.nukkitMode)
			{
				walkSetPermission(new File(appDirectory,"java"));
			}
			else
			{
				chmodExecutable(phpFile);
			}
		}
		catch(Exception e)
		{
			e.printStackTrace();
		}
	}
	
	private static void chmodExecutable(File file)
	{
		file.setExecutable(true,true);
		try
		{
			Runtime.getRuntime().exec(new String[]{getAppDirectory() + "/busybox","chmod","755",file.getAbsolutePath()}).waitFor();
		}
		catch(Exception ignored)
		{
			try
			{
				Runtime.getRuntime().exec(new String[]{"chmod","755",file.getAbsolutePath()}).waitFor();
			}
			catch(Exception ignored2)
			{
			}
		}
	}
	
	public static void copyStream(InputStream is,OutputStream os) throws IOException
	{
		copyStream(is,os,true);
	}
	
	public static void copyStream(InputStream is,OutputStream os,boolean close) throws IOException
	{
		int cou;
		byte[] buffer=new byte[8192];
		while((cou=is.read(buffer))!=-1)
		{
			os.write(buffer,0,cou);
		}
		if(close)
		{
			is.close();
			os.close();
		}
	}
	
	public static URLConnection openNetConnection(String url) throws Exception
	{
		URL req=new URL(url);
		URLConnection connection=req.openConnection();
		connection.setConnectTimeout(15000);
		connection.setReadTimeout(30000);
		connection.connect();
		return connection;
	}
	
	public static void installBinary(File target,Context ctx,String filename,String friendlyName) throws Exception
	{
		AssetManager assets=ctx.getAssets();
		ArrayList<String> ABIS=new ArrayList<>(), supportedABIS=new ArrayList<>();
		if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
		{
			Collections.addAll(ABIS,Build.SUPPORTED_ABIS);
		}
		else
		{
			ABIS.add(Build.CPU_ABI);
			if(Build.CPU_ABI2!=null && !Build.CPU_ABI.equals(Build.CPU_ABI2))
			{
				ABIS.add(Build.CPU_ABI2);
			}
		}
		Collections.addAll(supportedABIS,Objects.requireNonNull(assets.list(filename)));
		InputStream data=null;
		boolean compressed=false;
		for(String ABI : ABIS)
		{
			if(supportedABIS.contains(ABI + ".tar.xz"))
			{
				compressed=true;
				data=assets.open(filename + "/" + ABI + ".tar.xz");
				break;
			}
			if(supportedABIS.contains(ABI))
			{
				data=assets.open(filename + "/" + ABI);
				break;
			}
		}
		if(data==null)
		{
			throw new ABINotSupportedException(friendlyName);
		}
		target.delete();
		File writeTo=compressed ? new File(target + ".tar.xz") : target;
		copyStream(data,new FileOutputStream(writeTo));
		if(compressed)
		{
			Runtime.getRuntime().exec(new String[]{appDirectory+"/busybox","tar","-xf",writeTo.getAbsolutePath()},new String[0],appDirectory).waitFor();
			writeTo.delete();
		}
		chmodExecutable(target);
	}
	
	public static void installPHP(Context ctx,String version) throws Exception
	{
		installBinary(new File(getAppDirectory(),"php"),ctx,"php" + version,"PHP" + version);
	}
	
	public static void installPhpFromAsset(Context ctx,String filename) throws Exception
	{
		File appDir=getAppDirectory();
		File phpTarget=new File(appDir,"php");
		if(phpTarget.isDirectory())
		{
			deleteDirectory(phpTarget);
		}
		phpTarget.delete();
		File xzFile=new File(appDir,filename+".tar.xz");
		copyStream(ctx.getAssets().open("php/"+filename+".tar.xz"),new FileOutputStream(xzFile));
		File busyboxFile=new File(appDir,"busybox");
		ProcessBuilder pb=new ProcessBuilder(busyboxFile.getAbsolutePath(),"tar","-xJf",xzFile.getAbsolutePath());
		pb.directory(appDir);
		pb.redirectErrorStream(true);
		Process proc=pb.start();
		BufferedReader r=new BufferedReader(new InputStreamReader(proc.getInputStream()));
		StringBuilder out=new StringBuilder();String l;
		while((l=r.readLine())!=null) out.append(l).append("\n");
		r.close();
		int code=proc.waitFor();
		Log.e("PocketServer","tar exit="+code+" out="+out.toString());
		xzFile.delete();
		if(code!=0) throw new RuntimeException("解压失败("+code+"):\n"+out.toString());
		File extracted=new File(appDir,filename);
		if(!extracted.exists())
		{
			String listing=appDir.getAbsolutePath()+" 下文件: ";
			String[] children=appDir.list();
			if(children!=null) for(String c:children) listing+=c+" ";
			Log.e("PocketServer","未找到 "+filename+" 目录文件: "+listing);
			throw new RuntimeException("未找到 "+filename+"\n"+listing);
		}
		extracted.renameTo(phpTarget);
		if(!phpTarget.exists())
		{
			throw new RuntimeException("重命名失败");
		}
		chmodExecutable(phpTarget);
		File cacheTarget=new File(ctx.getCodeCacheDir(),"php");
		copyStream(new FileInputStream(phpTarget),new FileOutputStream(cacheTarget));
		chmodExecutable(cacheTarget);
		phpFile=phpTarget;
	}
	
	private static File findPhpBinary(File dir)
	{
		File[] files=dir.listFiles();
		if(files==null) return null;
		for(File f:files)
		{
			if(f.isFile() && f.getName().equals("php")) return f;
		}
		for(File f:files)
		{
			if(f.isDirectory())
			{
				File found=findPhpBinary(f);
				if(found!=null) return found;
			}
		}
		return null;
	}

	private static void deleteDirectory(File dir)
	{
		File[] files=dir.listFiles();
		if(files!=null)
		{
			for(File f:files)
			{
				if(f.isDirectory()) deleteDirectory(f);
				f.delete();
			}
		}
		dir.delete();
	}

	public static File getPhpFile()
	{
		return phpFile;
	}
	
	public static void installBusybox(Context ctx) throws Exception
	{
		File target=new File(getAppDirectory(),"busybox");
		if(!target.exists())
		{
			installBinary(target,ctx,"busybox","Busybox");
		}
	}
	
	public static void mountJavaLibrary() throws Exception
	{
		String suCmd=ConfigProvider.getBoolean("KusudMode",false) ? "ku.sud" : "su";
		String busybox=ServerUtils.getAppDirectory()+"/busybox";
		Runtime.getRuntime().exec(new String[]{suCmd,"-c",busybox+" mount -o rw,remount /"}).waitFor();
		if(!new File("/lib").exists())
		{
			Runtime.getRuntime().exec(new String[]{suCmd,"-c",busybox+" mkdir /lib"}).waitFor();
		}
		else
		{
			Runtime.getRuntime().exec(new String[]{suCmd,"-c",busybox+" umount /lib"}).waitFor();
		}
		Runtime.getRuntime()
			.exec(new String[]{suCmd,"-c",busybox+" mount -o bind "+ServerUtils.getAppDirectory()+"/java/lib /lib"})
			.waitFor();
		if(javaLibraryNotFound())
		{
			throw new RuntimeException("Mount failed.");
		}
	}
	
	public static boolean installedPHP()
	{
		return new File(getAppDirectory(),"php").exists();
	}
	
	public static boolean installedJava()
	{
		return new File(getAppDirectory(),"java/jre/bin/java").exists();
	}
	
	public static boolean javaLibraryNotFound()
	{
		String[] list=new File("/lib").list();
		if(list!=null)
		{
			for(String f : list)
			{
				if(f.contains("ld-linux.so"))
				{
					return false;
				}
			}
		}
		return true;
	}
	
	public static boolean installedServerSoftware()
	{
		if(MainActivity.nukkitMode)
		{
			return new File(getDataDirectory(),"Nukkit.jar").exists();
		}
		else
		{
			return new File(getDataDirectory(),"PocketMine-MP.phar").exists() || new File(getDataDirectory(),"src")
				.exists();
		}
	}
}
